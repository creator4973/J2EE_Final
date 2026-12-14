package vn.edu.center.teaching;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static vn.edu.center.teaching.TeachingService.*;

@WebMvcTest(TeachingController.class)
@ContextConfiguration(classes = AttendanceWebTest.Fixtures.class)
@AutoConfigureMockMvc(addFilters = false)
class AttendanceWebTest {
    @org.springframework.boot.test.context.TestComponent
    @Configuration(proxyBeanMethods = false)
    @Import({TeachingController.class, TeachingService.class})
    static class Fixtures {
        @Bean TestRows rows() { return new TestRows(); }
        @Bean TeachingTest.Scope scope() { return new TeachingTest.Scope(); }
    }

    // Synthetic JDBC boundary for MVC and policy checks. TeachingTest covers the MySQL writes.
    static class TestRows extends JdbcTemplate {
        String status;
        CoverRole role;
        final List<Long> writes = new ArrayList<>();
        @Override public void afterPropertiesSet() {}
        @Override @SuppressWarnings("unchecked")
        public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
            if (sql.contains("from teaching_lessons")) {
                return (List<T>) List.of(new Lesson(7, 10, "Toán", LocalDate.of(2026, 3, 16),
                        LocalTime.NOON, "teacher", status, null, role,
                        role == null ? null : role == CoverRole.ASSISTANT ? "helper" : "cover", null));
            }
            if (sql.contains("left join teaching_attendance")) {
                return (List<T>) List.of(new Member(10, "Minh An", "EXCUSED", "Đã duyệt"),
                        new Member(11, "Hà", "PENDING", "Đang chờ"), new Member(12, "Lan", null, null),
                        new Member(13, "Bình", "LATE", null), new Member(14, "Thư", "ABSENT", null));
            }
            return List.of();
        }
        @Override public int update(String sql, Object... args) {
            writes.add((Long) args[1]);
            return 1;
        }
    }

    @Autowired MockMvc mvc;
    @Autowired TestRows rows;
    @Autowired TeachingTest.Scope scope;

    @BeforeEach void setup() {
        rows.writes.clear();
        rows.status = "SCHEDULED";
        rows.role = null;
        scope.actor = "teacher";
        scope.group = 10;
    }

    @Test void approvedAndPendingLeaveAreProtectedForAllOrdinaryMarks() throws Exception {
        for (long enrollment : List.of(10L, 11L)) {
            for (String mark : List.of("PRESENT", "LATE", "ABSENT")) {
                mvc.perform(post("/teaching/7/attendance").param("enrollmentId", "" + enrollment).param("mark", mark))
                        .andExpect(status().isConflict());
            }
        }
        assertThat(rows.writes).isEmpty();
    }

    @Test void onlyUnrecordedRowsAreFilledAndTheTeacherCanSeeCounts() throws Exception {
        mvc.perform(get("/teaching/7")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Nghỉ có phép")))
                .andExpect(content().string(containsString("Chưa điểm danh (1)")))
                .andExpect(content().string(containsString("/teaching/7/attendance/present")));
        mvc.perform(post("/teaching/7/attendance/present")).andExpect(status().is3xxRedirection());
        assertThat(rows.writes).containsExactly(12L);
    }

    @Test void onlyAssignedCoverCanUseBulkAndCancelledLessonsStayClosed() throws Exception {
        rows.role = CoverRole.SUBSTITUTE;
        mvc.perform(post("/teaching/7/attendance/present")).andExpect(status().isForbidden());
        scope.actor = "cover";
        mvc.perform(post("/teaching/7/attendance/present")).andExpect(status().is3xxRedirection());
        rows.role = CoverRole.ASSISTANT;
        mvc.perform(post("/teaching/7/attendance/present")).andExpect(status().isForbidden());
        scope.actor = "helper";
        mvc.perform(post("/teaching/7/attendance/present")).andExpect(status().is3xxRedirection());
        rows.status = "CANCELLED";
        mvc.perform(post("/teaching/7/attendance/present")).andExpect(status().isConflict());
        assertThat(rows.writes).containsExactly(12L, 12L);
    }

    @Test void noBulkOrDirectWritesByUnassignedTeacherFamilyOrAdmin() throws Exception {
        for (String actor : List.of("cover", "family", "admin", "helper")) {
            scope.actor = actor;
            mvc.perform(post("/teaching/7/attendance/present")).andExpect(status().isForbidden());
            mvc.perform(post("/teaching/7/attendance").param("enrollmentId", "12").param("mark", "LATE"))
                    .andExpect(status().isForbidden());
        }
        assertThat(rows.writes).isEmpty();
    }
}
