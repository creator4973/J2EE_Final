package vn.edu.center.finance;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.edu.center.MySqlTestSchema;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.edu.center.domain.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@MySqlTestSchema
@SpringBootTest
class FinanceRosterTest {
    @MockitoBean FinanceRoster roster;
    @Autowired FinanceService finance;
    @Autowired FinanceReport report;
    @Autowired StudentRepository students;
    @Autowired StudyClassRepository classes;
    @Autowired EnrollmentRepository enrollments;

    @Test
    void deliveryUsesMembershipOnTheLessonDateAndRespectsExplicitGroupType() {
        var group = classes.save(new StudyClass("TUITION", "Lớp mẫu"));
        long classId = group.getId();
        long first = enrollments.save(new Enrollment(students.save(new Student("S-1", "Học viên A")), group)).getId();
        long next = enrollments.save(new Enrollment(students.save(new Student("S-2", "Học viên B")), group)).getId();
        LocalDate day = LocalDate.of(2025, 2, 1);
        when(roster.isOneToOne(classId)).thenReturn(true);
        when(roster.activeEnrollmentIds(classId, day)).thenReturn(Set.of(first));
        when(roster.activeEnrollmentIds(classId, day.plusDays(1))).thenReturn(Set.of(next));
        when(roster.activeEnrollmentIds(classId, day.minusDays(1))).thenReturn(Set.of());

        finance.setTeacherRate("teacher", 90_000);
        finance.setPlan(first, "LESSON", 140_000);
        finance.setPlan(next, "MONTH", 700_000);
        assertThatThrownBy(() -> finance.charge(next, day, "MONTH", 700_000)).isInstanceOf(FinanceException.class);
        assertThatThrownBy(() -> finance.recordDeliveredLesson(60L, classId, "teacher", day.minusDays(1)))
                .isInstanceOf(FinanceException.class);

        finance.recordDeliveredLesson(61L, classId, "teacher", day);
        finance.recordDeliveredLesson(62L, classId, "teacher", day.plusDays(1));
        var result = report.dashboard(null);
        assertThat(result.charges()).extracting(FinanceReport.Charge::enrollmentId).containsExactly(first);
        assertThat(result.stats().billed()).isEqualTo(140_000);
        assertThat(result.stats().earned()).isEqualTo(180_000);

        when(roster.isOneToOne(classId)).thenReturn(false);
        assertThatThrownBy(() -> finance.setPlan(next, "LESSON", 50_000)).isInstanceOf(FinanceException.class);
    }
}
