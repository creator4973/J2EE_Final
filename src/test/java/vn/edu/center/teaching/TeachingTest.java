package vn.edu.center.teaching;

import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import vn.edu.center.MySqlTestSchema;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(classes = TeachingTest.App.class,
        properties = "spring.sql.init.schema-locations=classpath:schema.sql,classpath:teaching.sql")
@AutoConfigureMockMvc(addFilters = false) // Synthetic scope here. Root tests the shared login filter chain.
class TeachingTest {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({TeachingService.class, TeachingController.class})
    static class App {
        @Bean Scope scope() { return new Scope(); }
        @Bean LessonCompletion completion(JdbcTemplate db, Scope scope) {
            return (lesson, group, teacher, date) -> {
                db.update("insert into test_credit values (?,?,?,?)", lesson, group, teacher, date);
                if (scope.failCredit) throw new IllegalStateException("Synthetic callback failure");
            };
        }
    }

    static class Scope implements TeachingAccess {
        boolean failCredit;
        String actor;
        long group;
        public String username() { return actor; }
        public boolean isAdmin() { return "admin".equals(actor); }
        public boolean isAssignedTeacher(String name, long classId) {
            return classId == group && "teacher".equals(name);
        }
        public boolean isTeacher(String name) {
            return "teacher".equals(name) || "cover".equals(name);
        }
        public boolean isAssistant(String name) { return "helper".equals(name); }
        public boolean represents(long enrollment) {
            return "family".equals(actor) && enrollment == group;
        }
        public boolean isActive(long enrollment, LocalDate date) {
            return enrollment != group + 1 || date.isAfter(LocalDate.of(2026, 3, 2));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired Scope scope;
    @Autowired TeachingService service;
    long group;

    @BeforeEach
    void setup() {
        db.execute("create table if not exists test_credit (lesson_id bigint primary key, class_id bigint, teacher varchar(100), dt date)");
        scope.failCredit = false;
        scope.group += 10;
        group = scope.group;
        scope.actor = "teacher";
        for (long id : new long[] {group, group + 2}) {
            db.update("insert into study_classes(id, code, name) values(?,?,?)", id, "C" + id, "Class " + id);
        }
        for (long id = group; id <= group + 2; id++) {
            db.update("insert into students(id, code, full_name) values (?,?,?)", id, "S" + id, "Student " + id);
            db.update("insert into enrollments(id, student_id, study_class_id) values (?,?,?)",
                    id, id, id == group + 2 ? id : group);
        }
    }

    private MockHttpServletRequestBuilder generate() {
        return post("/teaching/generate").param("classId", "" + group).param("firstDate", "2026-03-02")
                .param("startTime", "18:30").param("weeks", "3");
    }

    private long[] lessons() throws Exception {
        mvc.perform(generate()).andExpect(status().is3xxRedirection());
        return db.queryForList("select id from teaching_lessons where class_id=? order by lesson_date", Long.class, group)
                .stream().mapToLong(Long::longValue).toArray();
    }

    private String state(long id) {
        return db.queryForObject("select status from teaching_lessons where id=?", String.class, id);
    }

    @Test
    void weeklyGenerationIsIdempotentAndCancellationSurvivesRegeneration() throws Exception {
        long[] ids = lessons();
        assertThat(ids).hasSize(3);
        assertThat(db.queryForList("select lesson_date from teaching_lessons where class_id=? order by lesson_date",
                LocalDate.class, group)).containsExactly(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 16));
        mvc.perform(post("/teaching/{id}/cancel", ids[1])).andExpect(status().is3xxRedirection());
        assertThat(lessons()).containsExactly(ids);
        assertThat(state(ids[0])).isEqualTo("SCHEDULED");
        assertThat(state(ids[1])).isEqualTo("CANCELLED");
        assertThat(state(ids[2])).isEqualTo("SCHEDULED");
        mvc.perform(post("/teaching/{id}/complete", ids[1])).andExpect(status().isConflict());
        assertThat(db.queryForList("select * from test_credit where lesson_id=?", ids[1])).isEmpty();
        mvc.perform(get("/teaching")).andExpect(status().isOk())
                .andExpect(content().string(containsString("18:30")))
                .andExpect(content().string(containsString("Đã hủy")));
    }

    @Test
    void inaccessibleClassesNeverReachTheSchedule() throws Exception {
        scope.actor = "cover";
        mvc.perform(generate()).andExpect(status().isForbidden());
        scope.actor = "teacher";
        mvc.perform(generate().param("teacher", "cover")).andExpect(status().isForbidden());
        mvc.perform(post("/teaching/generate").param("classId", "" + group).param("firstDate", "2026-03-02")
                .param("startTime", "18:30").param("weeks", "0")).andExpect(status().isBadRequest());
        scope.actor = null;
        mvc.perform(get("/teaching")).andExpect(status().isForbidden());
    }

    @Test
    void onlyDatedRosterMembersCanBeMarkedAndStudentsSeeOnlyTheirRows() throws Exception {
        long[] ids = lessons();
        mvc.perform(get("/teaching/{id}", ids[0])).andExpect(status().isOk())
                .andExpect(content().string(containsString("Student " + group)))
                .andExpect(content().string(not(containsString("Student " + (group + 1)))));
        mvc.perform(get("/teaching/{id}", ids[1])).andExpect(status().isOk())
                .andExpect(content().string(containsString("Student " + (group + 1))));
        for (long enrollment : new long[]{group + 1, group + 2}) {
            mvc.perform(attendance(ids[0], enrollment, "PRESENT")).andExpect(status().isForbidden());
        }
        mvc.perform(attendance(ids[0], group, "PRESENT")).andExpect(status().is3xxRedirection());
        mvc.perform(attendance(ids[0], group, "ABSENT")).andExpect(status().is3xxRedirection());
        assertThat(db.queryForList("select mark from teaching_attendance where lesson_id=?", String.class, ids[0]))
                .containsExactly("ABSENT");
        scope.actor = "family";
        mvc.perform(attendance(ids[1], group, "PRESENT")).andExpect(status().isForbidden());
        mvc.perform(get("/teaching/{id}", ids[1])).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Student " + (group + 1)))));
    }

    private MockHttpServletRequestBuilder attendance(long lesson, long enrollment, String mark) {
        return post("/teaching/{id}/attendance", lesson).param("enrollmentId", "" + enrollment).param("mark", mark);
    }

    @Test
    void leaveRequiresTheRepresentedEnrollmentAndApprovalByTheClassTeacher() throws Exception {
        long lesson = lessons()[1];
        scope.actor = "family";
        mvc.perform(post("/teaching/{id}/leave", lesson).param("enrollmentId", "" + (group + 1))
                .param("reason", "Busy")).andExpect(status().isForbidden());
        mvc.perform(post("/teaching/{id}/leave", lesson).param("enrollmentId", "" + group)
                .param("reason", "Busy")).andExpect(status().is3xxRedirection());
        scope.actor = "admin";
        mvc.perform(approve(lesson)).andExpect(status().isForbidden());
        scope.actor = "teacher";
        mvc.perform(get("/teaching/{id}", lesson)).andExpect(content().string(containsString("Busy")));
        mvc.perform(approve(lesson)).andExpect(status().is3xxRedirection());
        mvc.perform(approve(lesson)).andExpect(status().isConflict());
        mvc.perform(attendance(lesson, group, "PRESENT")).andExpect(status().isConflict());
        assertThat(db.queryForObject("select mark from teaching_attendance where lesson_id=?", String.class, lesson))
                .isEqualTo("EXCUSED");
    }

    @Test
    void fillPresentPreservesApprovedLeaveAndTheRecordedReasonOnRetry() throws Exception {
        long lesson = lessons()[1];
        scope.actor = "family";
        mvc.perform(post("/teaching/{id}/leave", lesson).param("enrollmentId", "" + group)
                .param("reason", "Khám bệnh")).andExpect(status().is3xxRedirection());
        scope.actor = "teacher";
        mvc.perform(approve(lesson)).andExpect(status().is3xxRedirection());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/teaching/{id}/attendance/present", lesson)).andExpect(status().is3xxRedirection());
        }
        for (String mark : java.util.List.of("PRESENT", "ABSENT", "LATE")) {
            mvc.perform(attendance(lesson, group, mark)).andExpect(status().isConflict());
        }
        assertThat(db.queryForList("select mark from teaching_attendance where lesson_id=? order by enrollment_id",
                String.class, lesson)).containsExactly("EXCUSED", "PRESENT");
        assertThat(db.queryForObject("select leave_reason from teaching_attendance where lesson_id=? and enrollment_id=?",
                String.class, lesson, group)).isEqualTo("Khám bệnh");
    }

    private MockHttpServletRequestBuilder approve(long lesson) {
        return post("/teaching/{id}/decide-leave", lesson).param("enrollmentId", "" + group).param("approved", "true");
    }

    private MockHttpServletRequestBuilder assign(long id, String person, String role) {
        return post("/admin/teaching/{id}/cover", id).param("username", person).param("role", role);
    }

    private void cover(long lesson, String name, String role) throws Exception {
        scope.actor = "teacher";
        mvc.perform(post("/teaching/{id}/cover", lesson).param("reason", "Travel")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/teaching")).andExpect(status().isForbidden());
        mvc.perform(assign(lesson, name, role)).andExpect(status().isForbidden());
        scope.actor = "admin";
        mvc.perform(get("/admin/teaching")).andExpect(status().isOk()).andExpect(content().string(containsString("Travel")));
        mvc.perform(assign(lesson, "unknown", role)).andExpect(status().isForbidden());
        mvc.perform(assign(lesson, name, role)).andExpect(status().is3xxRedirection());
        mvc.perform(assign(lesson, name, role)).andExpect(status().isConflict());
        scope.actor = name;
    }

    @Test
    void substituteHasOneLessonAndGetsExactlyOneTransactionalCredit() throws Exception {
        long[] ids = lessons();
        cover(ids[0], "cover", "SUBSTITUTE");
        mvc.perform(get("/teaching/{id}", ids[0])).andExpect(status().isOk());
        mvc.perform(get("/teaching/{id}", ids[1])).andExpect(status().isForbidden());
        mvc.perform(attendance(ids[1], group, "PRESENT")).andExpect(status().isForbidden());
        mvc.perform(attendance(ids[0], group, "PRESENT")).andExpect(status().is3xxRedirection());
        scope.actor = "teacher";
        mvc.perform(post("/teaching/{id}/complete", ids[0])).andExpect(status().isForbidden());
        scope.actor = "cover";
        mvc.perform(post("/teaching/{id}/complete", ids[0])).andExpect(status().is3xxRedirection());
        mvc.perform(post("/teaching/{id}/complete", ids[0])).andExpect(status().isConflict());
        mvc.perform(post("/teaching/{id}/cancel", ids[0])).andExpect(status().isForbidden());
        scope.actor = "teacher";
        mvc.perform(post("/teaching/{id}/cancel", ids[0])).andExpect(status().isConflict());
        assertThat(state(ids[0])).isEqualTo("COMPLETED");
        assertThat(db.queryForList("select teacher from test_credit where lesson_id=? and class_id=? and dt=date '2026-03-02'",
                String.class, ids[0], group)).containsExactly("cover");
    }

    @Test
    void assistantMayMarkOnlyTheirLessonAndNeverTakesTeacherCredit() throws Exception {
        long[] ids = lessons();
        cover(ids[0], "helper", "ASSISTANT");
        mvc.perform(attendance(ids[0], group, "PRESENT")).andExpect(status().is3xxRedirection());
        mvc.perform(attendance(ids[1], group, "PRESENT")).andExpect(status().isForbidden());
        mvc.perform(post("/teaching/{id}/complete", ids[0])).andExpect(status().isForbidden());
        scope.actor = "teacher";
        mvc.perform(post("/teaching/{id}/complete", ids[0])).andExpect(status().is3xxRedirection());
        assertThat(db.queryForObject("select teacher from test_credit where lesson_id=?", String.class, ids[0])).isEqualTo("teacher");
    }

    @Test
    void callbackFailureRollsBackLessonAndCreditTogether() throws Exception {
        long id = lessons()[0];
        cover(id, "cover", "SUBSTITUTE");
        scope.failCredit = true;
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().isServiceUnavailable());
        assertThat(state(id)).isEqualTo("SCHEDULED");
        assertThat(db.queryForList("select * from test_credit where lesson_id=?", id)).isEmpty();
        scope.failCredit = false;
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().is3xxRedirection());
        assertThat(state(id)).isEqualTo("COMPLETED");
    }

    private MockHttpServletRequestBuilder homework(long lesson, String title, String dueDate) {
        return post("/teaching/{id}/homework", lesson).param("title", title).param("dueDate", dueDate);
    }

    private MockHttpServletRequestBuilder done(long lesson, long task, long enrollment) {
        return post("/teaching/{id}/homework/{task}/done", lesson, task).param("enrollmentId", "" + enrollment);
    }

    @Test
    void homeworkStaysWithinItsLessonAndDatedRosterEvenAfterCompletion() throws Exception {
        long[] ids = lessons();
        mvc.perform(homework(ids[0], "  ", "2026-03-05")).andExpect(status().isBadRequest());
        mvc.perform(homework(ids[0], "Exercise", "2026-03-01")).andExpect(status().isBadRequest());
        mvc.perform(homework(ids[0], "Exercise", "2026-03-05")).andExpect(status().is3xxRedirection());
        long task = db.queryForObject("select id from teaching_homework where lesson_id=?", Long.class, ids[0]);
        mvc.perform(done(ids[0], task, group + 1)).andExpect(status().isForbidden());
        mvc.perform(done(ids[0], task, group + 2)).andExpect(status().isForbidden());
        mvc.perform(done(ids[1], task, group)).andExpect(status().isForbidden());
        mvc.perform(post("/teaching/{id}/complete", ids[0])).andExpect(status().is3xxRedirection());
        scope.actor = "family";
        mvc.perform(homework(ids[0], "Injected", "2026-03-05")).andExpect(status().isForbidden());
        mvc.perform(get("/teaching/{id}", ids[0])).andExpect(content().string(containsString("Exercise")));
        mvc.perform(done(ids[0], task, group)).andExpect(status().is3xxRedirection());
        mvc.perform(done(ids[0], task, group)).andExpect(status().is3xxRedirection());
        assertThat(db.queryForList("select enrollment_id from teaching_done where homework_id=?", Long.class, task))
                .containsExactly(group);
        mvc.perform(get("/teaching/{id}", ids[0])).andExpect(content().string(containsString("Đã hoàn thành")));
    }

    @Test
    void classTeacherCanRecordDoneButCancelledLessonsRejectHomework() throws Exception {
        long id = lessons()[1];
        mvc.perform(homework(id, "Homework", "2026-03-12")).andExpect(status().is3xxRedirection());
        long task = db.queryForObject("select id from teaching_homework where lesson_id=?", Long.class, id);
        mvc.perform(done(id, task, group + 1)).andExpect(status().is3xxRedirection());
        mvc.perform(post("/teaching/{id}/cancel", id)).andExpect(status().is3xxRedirection());
        mvc.perform(homework(id, "Extra", "2026-03-13")).andExpect(status().isConflict());
        mvc.perform(done(id, task, group)).andExpect(status().isConflict());
    }

    @Test
    void pendingRequestsBlockCompletionAndARejectedRequestDoesNotGrantAccess() throws Exception {
        long id = lessons()[0];
        mvc.perform(post("/teaching/{id}/cover", id).param("reason", "Urgent")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().isConflict());
        scope.actor = "admin";
        mvc.perform(assign(id, "helper", "SUBSTITUTE")).andExpect(status().isForbidden());
        mvc.perform(assign(id, "cover", "ASSISTANT")).andExpect(status().isForbidden());
        mvc.perform(assign(id, "cover", "REJECTED")).andExpect(status().is3xxRedirection());
        scope.actor = "cover";
        mvc.perform(get("/teaching/{id}", id)).andExpect(status().isForbidden());
        scope.actor = "family";
        mvc.perform(post("/teaching/{id}/leave", id).param("enrollmentId", "" + group)
                .param("reason", "Conflict")).andExpect(status().is3xxRedirection());
        scope.actor = "teacher";
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().isConflict());
        mvc.perform(post("/teaching/{id}/decide-leave", id).param("enrollmentId", "" + group)
                .param("approved", "false")).andExpect(status().is3xxRedirection());
        mvc.perform(attendance(id, group, "PRESENT")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().is3xxRedirection());
    }

    @Test
    void missingCompletionAdapterLeavesTheLessonOpen() throws Exception {
        long id = lessons()[0];
        TeachingService unwired = new TeachingService(db, Optional.of(scope), Optional.empty());
        assertThatThrownBy(() -> unwired.complete(id))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode().value()).isEqualTo(503));
        assertThat(state(id)).isEqualTo("SCHEDULED");
    }

    @Test
    void substituteSeesTheLeaveDependencyUntilTheAssignedTeacherResolvesIt() throws Exception {
        long id = lessons()[0];
        scope.actor = "family";
        mvc.perform(post("/teaching/{id}/leave", id).param("enrollmentId", "" + group)
                .param("reason", "Private note")).andExpect(status().is3xxRedirection());
        cover(id, "cover", "SUBSTITUTE");
        mvc.perform(get("/teaching/{id}", id))
                .andExpect(content().string(containsString("giáo viên phụ trách")))
                .andExpect(content().string(not(containsString("Private note"))))
                .andExpect(content().string(not(containsString("/" + id + "/complete"))));
        mvc.perform(approve(id)).andExpect(status().isForbidden());
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().isConflict());
        scope.actor = "teacher";
        mvc.perform(approve(id)).andExpect(status().is3xxRedirection());
        scope.actor = "cover";
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().is3xxRedirection());
    }

    @Test
    void cancelledLessonDoesNotPresentAnActionablePendingLeave() throws Exception {
        long id = lessons()[0];
        scope.actor = "family";
        mvc.perform(post("/teaching/{id}/leave", id).param("enrollmentId", "" + group)
                .param("reason", "Request")).andExpect(status().is3xxRedirection());
        scope.actor = "teacher";
        mvc.perform(post("/teaching/{id}/cancel", id)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/teaching/{id}", id)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Chờ duyệt nghỉ"))));
        scope.actor = "cover";
        mvc.perform(post("/teaching/{id}/complete", id)).andExpect(status().isForbidden());
    }

    @Test
    void classScheduleAndSubstituteScheduleHaveDifferentScope() throws Exception {
        long[] ids = lessons();
        cover(ids[0], "cover", "SUBSTITUTE");
        mvc.perform(get("/teaching")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/teaching/" + ids[0] + "\"")))
                .andExpect(content().string(not(containsString("href=\"/teaching/" + ids[1] + "\""))));
        scope.actor = "family";
        mvc.perform(get("/teaching")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/teaching/" + ids[1] + "\"")))
                .andExpect(content().string(not(containsString("Travel"))));
    }

    @Test
    void concurrentCompletionCreditsTheLessonOnlyOnce() throws Exception {
        long id = lessons()[0];
        var start = new CyclicBarrier(2);
        Callable<Integer> finish = () -> {
            start.await();
            try {
                service.complete(id);
                return 200;
            } catch (ResponseStatusException rejected) {
                return rejected.getStatusCode().value();
            }
        };
        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = threads.submit(finish);
            var second = threads.submit(finish);
            assertThat(new int[]{first.get(), second.get()}).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(db.queryForList("select teacher from test_credit where lesson_id=?", String.class, id))
                .containsExactly("teacher");
    }
}
