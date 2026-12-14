package vn.edu.center;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import vn.edu.center.domain.*;
import vn.edu.center.teaching.TeachingService;

@Controller
class OverviewController {
    private final StudentRepository students;
    private final StudyClassRepository classes;
    private final EnrollmentRepository enrollments;
    private final JdbcTemplate db;
    private final TeachingService teaching;
    record GradeRow(Integer grade,long classCount) {}
    record TaskRow(String title,LocalDate dueDate,String className) {}

    OverviewController(StudentRepository students, StudyClassRepository classes,
                       EnrollmentRepository enrollments, JdbcTemplate db, TeachingService teaching) {
        this.students = students;
        this.classes = classes;
        this.enrollments = enrollments;
        this.db = db;
        this.teaching = teaching;
    }

    @GetMapping("/")
    String overview(Model model) {
        model.addAttribute("studentCount", students.count());
        model.addAttribute("classCount", classes.count());
        model.addAttribute("enrollmentCount", enrollments.count());
        var now = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var today = now.toLocalDate();
        var lessons = teaching.schedule().lessons();
        var todaysLessons = lessons.stream()
                .filter(l -> today.equals(l.lessonDate()) && !"CANCELLED".equals(l.status()))
                .toList();
        var requests = teaching.inbox();
        model.addAttribute("today", today);
        model.addAttribute("todayLabel", today.format(DateTimeFormatter.ofPattern(
                "EEEE, d 'tháng' M 'năm' yyyy", Locale.forLanguageTag("vi-VN"))));
        model.addAttribute("todayCount", todaysLessons.size());
        model.addAttribute("completedToday", todaysLessons.stream().filter(l -> "COMPLETED".equals(l.status())).count());
        model.addAttribute("requests", requests);
        if (!requests.isEmpty()) model.addAttribute("coverCandidates", teaching.coverCandidates());
        model.addAttribute("upcomingLessons", lessons.stream()
                .filter(TeachingService.Lesson::open)
                .filter(l -> !l.lessonDate().atTime(l.startTime()).isBefore(now))
                .limit(5).toList());
        model.addAttribute("activeStudents",db.queryForObject("""
            select count(distinct student_id) from enrollments
            where start_date<=? and (end_date is null or end_date>=?)
            """,Long.class,today,today));
        model.addAttribute("teacherCount",db.queryForObject("""
            select count(*) from staff_accounts where role='TEACHER' and enabled=true
            """,Long.class));
        model.addAttribute("gradeCounts",db.query("""
            select grade,count(*) from study_classes group by grade order by case when grade is null then 1 else 0 end, grade
            """,(rs,row)->new GradeRow(rs.getObject(1,Integer.class),rs.getLong(2))));
        model.addAttribute("presentMarks", attendance("PRESENT")+attendance("LATE"));
        model.addAttribute("absentMarks", attendance("ABSENT"));
        model.addAttribute("excusedMarks", attendance("EXCUSED"));
        model.addAttribute("tasks",db.query("""
            select h.title,h.due_date,c.name from homework h join study_classes c on c.id=h.study_class_id
            union all
            select h.title,h.due_date,c.name from teaching_homework h
            join teaching_lessons l on l.id=h.lesson_id join study_classes c on c.id=l.class_id
            where l.status<>'CANCELLED' order by 2,1
            """,(rs,row)->new TaskRow(rs.getString(1),rs.getObject(2,LocalDate.class),rs.getString(3))));
        model.addAttribute("roster", enrollments.findAll(Sort.by("id")));
        return "overview";
    }

    private long attendance(String mark) {
        return db.queryForObject("""
            select count(*) from teaching_attendance a join teaching_lessons l on l.id=a.lesson_id
            where a.mark=? and l.status<>'CANCELLED'
            """,Long.class,mark);
    }
}
