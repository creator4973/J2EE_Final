package vn.edu.center.teaching;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class TeachingService {
    public enum CoverRole { SUBSTITUTE, ASSISTANT, REJECTED }
    public enum Mark { PRESENT, LATE, ABSENT }

    public record Group(long id, String name) {}
    public record Candidate(String username, String displayName, String role) {}
    public record ClassTeacher(long classId, String username, String displayName) {}
    public record Lesson(long id, long classId, String className, LocalDate lessonDate, LocalTime startTime,
                         String teacher, String status, String coverReason, CoverRole coverRole,
                         String coverUsername, String actualTeacher) {
        public boolean open() { return "SCHEDULED".equals(status); }
        public boolean waiting() { return open() && coverReason != null && coverRole == null; }
        public String label() {
            return switch (status) {
                case "CANCELLED" -> "Đã hủy";
                case "COMPLETED" -> "Đã hoàn thành";
                default -> "Đã lên lịch";
            };
        }
    }
    public record Member(long enrollmentId, String fullName, String mark, String leaveReason) {}
    public record Caller(long id, String name) {}
    public record Schedule(List<Group> groups, List<Lesson> lessons, boolean admin) {}
    public record Task(long id, String title, LocalDate dueDate) {}
    public record Done(long homeworkId, long enrollmentId) {}
    public record Detail(Lesson lesson, List<Member> roster, boolean teacher, boolean lead,
                         boolean assistant, boolean admin, List<Task> tasks, Set<Done> done, java.util.Map<Long,List<Caller>> callers) {
        public long count(String mark) {
            return roster.stream().filter(m -> java.util.Objects.equals(m.mark(), mark)).count();
        }
        public boolean pendingLeave() {
            return count("PENDING") > 0;
        }
        public boolean finished(long homeworkId, long enrollmentId) {
            return done.contains(new Done(homeworkId, enrollmentId));
        }
    }

    private static final String LESSONS = """
            select l.*, c.name as class_name from teaching_lessons l
            join study_classes c on c.id=l.class_id
            """;
    private static final DataClassRowMapper<Lesson> MAPPER = new DataClassRowMapper<>(Lesson.class);

    private final JdbcTemplate db;
    private final Optional<TeachingAccess> access;
    private final Optional<LessonCompletion> completion;

    TeachingService(JdbcTemplate db, Optional<TeachingAccess> access, Optional<LessonCompletion> completion) {
        this.db = db;
        this.access = access;
        this.completion = completion;
    }

    private static void require(boolean condition, HttpStatus status) {
        if (!condition) throw new ResponseStatusException(status);
    }

    private TeachingAccess actor() {
        TeachingAccess a = access.orElseThrow(() -> new ResponseStatusException(FORBIDDEN));
        require(a.username() != null && !a.username().isBlank(), FORBIDDEN);
        return a;
    }

    private boolean teacher(TeachingAccess a, Lesson l) {
        return l.teacher().equals(a.username()) && a.isTeacher(a.username())
                && a.isAssignedTeacher(a.username(), l.classId());
    }

    private boolean lead(TeachingAccess a, Lesson l) {
        return l.coverRole() == CoverRole.SUBSTITUTE
                ? a.username().equals(l.coverUsername()) && a.isTeacher(a.username())
                : teacher(a, l);
    }

    private boolean assistant(TeachingAccess a, Lesson l) {
        return l.coverRole() == CoverRole.ASSISTANT && a.username().equals(l.coverUsername())
                && a.isAssistant(a.username());
    }

    @Transactional(readOnly = true)
    public Schedule schedule() {
        TeachingAccess a = actor();
        var groups = db.query("select id, name from study_classes order by name, id", new DataClassRowMapper<>(Group.class))
                .stream().filter(c -> a.isAdmin() || a.isTeacher(a.username())
                        && a.isAssignedTeacher(a.username(), c.id())).toList();
        // Group family links once without loading other students' names or leave requests.
        var family = new HashMap<Long, List<Long>>();
        if (!a.isAdmin()) {
            db.query("select id, study_class_id from enrollments", row -> {
                long enrollment = row.getLong("id");
                if (a.represents(enrollment)) {
                    family.computeIfAbsent(row.getLong("study_class_id"), key -> new ArrayList<>()).add(enrollment);
                }
            });
        }
        var lessons = db.query(LESSONS + " order by lesson_date, start_time, l.id", MAPPER)
                .stream().filter(l -> a.isAdmin() || teacher(a, l) || lead(a, l) || assistant(a, l)
                        || family.getOrDefault(l.classId(), List.of()).stream()
                        .anyMatch(e -> a.isActive(e, l.lessonDate()))).toList();
        return new Schedule(groups, lessons, a.isAdmin());
    }

    public int generate(long classId, LocalDate firstDate, LocalTime startTime, int weeks, String teacher) {
        TeachingAccess a = actor();
        String name = teacher == null || teacher.isBlank() ? a.username() : teacher.strip();
        require((a.isAdmin() || name.equals(a.username())) && a.isTeacher(name)
                && a.isAssignedTeacher(name, classId), FORBIDDEN);
        require(weeks >= 1 && weeks <= 52 && startTime.getSecond() == 0 && startTime.getNano() == 0, BAD_REQUEST);
        require(!db.queryForList("select id from study_classes where id=? for update", classId).isEmpty(), NOT_FOUND);
        int created = 0;
        for (int i = 0; i < weeks; i++) {
            LocalDate date = firstDate.plusWeeks(i);
            created += db.update("""
                    insert into teaching_lessons(class_id, lesson_date, start_time, teacher)
                    select ?, ?, ?, ? where not exists (
                        select 1 from teaching_lessons where class_id=? and lesson_date=? and start_time=?)
                    """, classId, date, startTime, name, classId, date, startTime);
        }
        return created;
    }

    // Lock before every mutation so assignment, cancellation and completion cannot race.
    private Lesson lookup(long id, boolean lock) {
        return db.query(LESSONS + " where l.id=?" + (lock ? " for update" : ""), MAPPER, id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private List<Member> roster(TeachingAccess a, Lesson l, boolean all) {
        return db.query("""
                select e.id as enrollment_id, s.full_name, t.mark, t.leave_reason
                from enrollments e join students s on s.id=e.student_id
                left join teaching_attendance t on t.enrollment_id=e.id and t.lesson_id=?
                where e.study_class_id=? order by s.full_name, e.id
                """, new DataClassRowMapper<>(Member.class), l.id(), l.classId()).stream()
                .filter(m -> (all || a.represents(m.enrollmentId())) && a.isActive(m.enrollmentId(), l.lessonDate()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Detail detail(long id) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, false);
        boolean staff = a.isAdmin() || teacher(a, l) || lead(a, l) || assistant(a, l);
        List<Member> roster = roster(a, l, staff);
        require(staff || !roster.isEmpty(), FORBIDDEN);
        var tasks = db.query("select * from teaching_homework where lesson_id=? order by due_date, id",
                new DataClassRowMapper<>(Task.class), id);
        var visible = roster.stream().map(Member::enrollmentId).collect(Collectors.toSet());
        var done = db.query("""
                select d.* from teaching_done d join teaching_homework h on h.id=d.homework_id
                where h.lesson_id=?
                """, new DataClassRowMapper<>(Done.class), id).stream()
                .filter(d -> visible.contains(d.enrollmentId())).collect(Collectors.toSet());
        var callers = new java.util.HashMap<Long,List<Caller>>();
        if (a.isAdmin() || teacher(a,l)) for (var member : roster) {
            callers.put(member.enrollmentId(), db.query("""
                select g.id, g.full_name from enrollments e join guardian_students gs on gs.student_id=e.student_id
                join guardians g on g.id=gs.guardian_id where e.id=? order by gs.primary_contact desc,g.full_name,g.id
                """, (rs,row)->new Caller(rs.getLong(1),rs.getString(2)),member.enrollmentId()));
        }
        return new Detail(l, roster, teacher(a, l), lead(a, l), assistant(a, l), a.isAdmin(), tasks, done, callers);
    }

    public void cancel(long id) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(a.isAdmin() || teacher(a, l), FORBIDDEN);
        require(l.open(), CONFLICT);
        db.update("update teaching_lessons set status='CANCELLED' where id=?", id);
    }

    private Member member(TeachingAccess a, Lesson l, long enrollmentId) {
        return roster(a, l, true).stream().filter(m -> m.enrollmentId() == enrollmentId)
                .findFirst().orElseThrow(() -> new ResponseStatusException(FORBIDDEN));
    }

    public void mark(long id, long enrollmentId, Mark mark) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(lead(a, l) || assistant(a, l), FORBIDDEN);
        require(l.open(), CONFLICT);
        Member row = member(a, l, enrollmentId);
        require(!"PENDING".equals(row.mark()) && !"EXCUSED".equals(row.mark()), CONFLICT);
        db.update("""
                insert into teaching_attendance(lesson_id, enrollment_id, mark)
                values(?, ?, ?) on duplicate key update
                    mark = case when mark in ('EXCUSED','PENDING') then mark else ? end
                """, id, enrollmentId, mark.name(), mark.name());
    }

    /** Take the same lesson lock as individual edits. Only fill missing attendance rows. */
    public int markUnrecordedPresent(long id) {
        TeachingAccess a = actor();
        Lesson lesson = lookup(id, true);
        require(lead(a, lesson) || assistant(a, lesson), FORBIDDEN);
        require(lesson.open(), CONFLICT);
        int recorded = 0;
        for (Member student : roster(a, lesson, true)) {
            if (student.mark() == null) {
                recorded += db.update("""
                        insert into teaching_attendance(lesson_id, enrollment_id, mark)
                        values (?, ?, 'PRESENT')
                        """, id, student.enrollmentId());
            }
        }
        return recorded;
    }

    private String reason(String input) {
        require(input != null && !input.isBlank() && input.strip().length() <= 300, BAD_REQUEST);
        return input.strip();
    }

    public void requestLeave(long id, long enrollmentId, String input) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(a.represents(enrollmentId), FORBIDDEN);
        require(l.open(), CONFLICT);
        require(member(a, l, enrollmentId).mark() == null, CONFLICT);
        db.update("""
                insert into teaching_attendance(lesson_id, enrollment_id, mark, leave_reason)
                values(?, ?, 'PENDING', ?)
                """, id, enrollmentId, reason(input));
    }

    public void recordPhoneLeave(long id, long enrollmentId, long guardianId, String input) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(a.isAdmin() || teacher(a,l), FORBIDDEN);
        require(l.open(), CONFLICT);
        require(member(a,l,enrollmentId).mark() == null, CONFLICT);
        require(!db.queryForList("""
                select gs.guardian_id from guardian_students gs
                join enrollments e on e.student_id=gs.student_id
                where e.id=? and gs.guardian_id=?
                """, Long.class, enrollmentId, guardianId).isEmpty(),FORBIDDEN);
        db.update("""
            insert into teaching_attendance(lesson_id,enrollment_id,mark,leave_reason,leave_guardian_id,leave_recorded_by)
            values(?,?,'PENDING',?,?,?)
            """,id,enrollmentId,reason(input),guardianId,a.username());
    }

    public void decideLeave(long id, long enrollmentId, boolean approved) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(teacher(a, l), FORBIDDEN);
        require(l.open(), CONFLICT);
        require("PENDING".equals(member(a, l, enrollmentId).mark()), CONFLICT);
        db.update("update teaching_attendance set mark=? where lesson_id=? and enrollment_id=?",
                approved ? "EXCUSED" : "REJECTED", id, enrollmentId);
    }

    public void requestCover(long id, String input) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(teacher(a, l), FORBIDDEN);
        require(l.open(), CONFLICT);
        require(l.coverReason() == null, CONFLICT);
        db.update("update teaching_lessons set cover_reason=? where id=?", reason(input), id);
    }

    @Transactional(readOnly = true)
    public List<ClassTeacher> schedulingTeachers() {
        require(actor().isAdmin(), FORBIDDEN);
        return db.query("""
                select cs.class_id, a.username, a.display_name from class_staff cs
                join staff_accounts a on a.username=cs.username
                where a.enabled=true and a.role='TEACHER'
                order by a.display_name, a.username
                """, new DataClassRowMapper<>(ClassTeacher.class));
    }

    @Transactional(readOnly = true)
    public List<Candidate> coverCandidates() {
        require(actor().isAdmin(), FORBIDDEN);
        return db.query("""
                select username, display_name, role from staff_accounts
                where enabled=true and role in ('TEACHER', 'ASSISTANT')
                order by display_name, username
                """, new DataClassRowMapper<>(Candidate.class));
    }

    @Transactional(readOnly = true)
    public List<Lesson> inbox() {
        require(actor().isAdmin(), FORBIDDEN);
        return db.query(LESSONS + """
                where status='SCHEDULED' and cover_reason is not null and cover_role is null
                order by lesson_date, start_time, l.id
                """, MAPPER);
    }

    public void assign(long id, String username, CoverRole role) {
        TeachingAccess a = actor();
        require(a.isAdmin(), FORBIDDEN);
        Lesson l = lookup(id, true);
        require(l.waiting(), CONFLICT);
        String name = null;
        if (role != CoverRole.REJECTED) {
            require(username != null && !username.isBlank() && username.strip().length() <= 128, BAD_REQUEST);
            name = username.strip();
            require(!l.teacher().equals(name) && (role == CoverRole.SUBSTITUTE
                    ? a.isTeacher(name) : a.isAssistant(name)), FORBIDDEN);
        }
        db.update("update teaching_lessons set cover_role=?, cover_username=? where id=?", role.name(), name, id);
    }

    public void homework(long id, String title, LocalDate dueDate) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(lead(a, l), FORBIDDEN);
        require(!"CANCELLED".equals(l.status()), CONFLICT);
        require(!title.isBlank() && title.strip().length() <= 160 && !dueDate.isBefore(l.lessonDate()), BAD_REQUEST);
        db.update("insert into teaching_homework(lesson_id, title, due_date) values(?,?,?)", id, title.strip(), dueDate);
    }

    public void done(long id, long homeworkId, long enrollmentId) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(lead(a, l) || a.represents(enrollmentId), FORBIDDEN);
        require(!"CANCELLED".equals(l.status()), CONFLICT);
        member(a, l, enrollmentId);
        // The lesson row is locked. A repeated completion is a successful no-op.
        require(db.queryForObject("select count(*) from teaching_homework where id=? and lesson_id=?",
                Long.class, homeworkId, id) == 1, FORBIDDEN);
        db.update("""
                insert into teaching_done(homework_id, enrollment_id) values(?, ?)
                on duplicate key update enrollment_id = ?
                """, homeworkId, enrollmentId, enrollmentId);
    }

    public void complete(long id) {
        TeachingAccess a = actor();
        Lesson l = lookup(id, true);
        require(lead(a, l), FORBIDDEN);
        require(l.open(), CONFLICT);
        require(!l.waiting() && roster(a, l, true).stream().noneMatch(m -> "PENDING".equals(m.mark())), CONFLICT);
        LessonCompletion hook = completion.orElseThrow(() -> new ResponseStatusException(SERVICE_UNAVAILABLE));
        db.update("update teaching_lessons set status='COMPLETED', actual_teacher=? where id=?", a.username(), id);
        try {
            hook.complete(id, l.classId(), a.username(), l.lessonDate());
        } catch (RuntimeException failure) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Lesson completion failed", failure);
        }
    }
}
