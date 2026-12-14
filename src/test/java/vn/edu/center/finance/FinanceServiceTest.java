package vn.edu.center.finance;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.edu.center.MySqlTestSchema;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.center.domain.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MySqlTestSchema
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class FinanceServiceTest {
    private static final LocalDate DAY = LocalDate.of(2025, 4, 30);
    @Autowired FinanceService finance;
    @Autowired FinanceReport report;
    @Autowired TransactionTemplate transaction;
    @Autowired StudentRepository students;
    @Autowired StudyClassRepository classes;
    @Autowired EnrollmentRepository enrollments;

    private StudyClass group;
    private long enrollment;

    @BeforeEach
    void createEnrollment() {
        group = classes.save(new StudyClass("FIN01", "Lớp mẫu"));
        var student = students.save(new Student("FIN-S1", "Học viên mẫu"));
        enrollment = enrollments.save(new Enrollment(student, group, DAY.minusYears(2), null)).getId();
    }

    @Test
    void calendarMonthIsUniquePerEnrollmentAndOriginalPriceIsRetained() {
        finance.setPlan(enrollment, "MONTH", 800_000);
        finance.charge(enrollment, DAY, "MONTH", 800_000);
        finance.setPlan(enrollment, "MONTH", 900_000);
        assertThatThrownBy(() -> finance.charge(enrollment, DAY.withDayOfMonth(1), "MONTH", 900_000))
                .isInstanceOf(DataIntegrityViolationException.class);
        finance.charge(enrollment, DAY.plusDays(1), "MONTH", 900_000);
        finance.charge(enrollment, DAY.minusYears(1), "MONTH", 900_000);

        var second = students.save(new Student("FIN-S2", "Học viên mẫu"));
        long other = enrollments.save(new Enrollment(second, group, DAY.minusYears(2), null)).getId();
        finance.setPlan(other, "MONTH", 700_000);
        finance.charge(other, DAY, "MONTH", 700_000);
        var april = report.dashboard(YearMonth.from(DAY));
        assertThat(april.stats().billed()).isEqualTo(1_500_000);
        assertThat(april.charges()).extracting(FinanceReport.Charge::amount)
                .containsExactly(900_000L, 700_000L, 800_000L, 900_000L);
        assertThat(april.stats().outstanding()).isEqualTo(3_300_000);
        assertThatThrownBy(() -> finance.setPlan(other, "LESSON", 50_000))
                .isInstanceOf(FinanceException.class);
    }

    @Test
    void noDeliveryOrRolledBackCompletionCreatesNeitherFeeNorWage() {
        group.configure(7,true);
        classes.saveAndFlush(group);
        finance.setPlan(enrollment, "LESSON", 120_000);
        finance.setTeacherRate("teacher", 90_000);
        // A cancellation sends no delivery event. A manual bill must not bypass completion.
        assertThatThrownBy(() -> finance.charge(enrollment, DAY, "LESSON", 120_000))
                .isInstanceOf(FinanceException.class);
        assertNothingDelivered();
        transaction.executeWithoutResult(status -> {
            finance.recordDeliveredLesson(71L, group.getId(), "teacher", DAY);
            status.setRollbackOnly();
        });
        assertNothingDelivered();
        assertThatThrownBy(() -> finance.recordDeliveredLesson(72L, group.getId(), "unpriced", DAY))
                .isInstanceOf(FinanceException.class);
        assertNothingDelivered();
    }

    @Test
    void missingTuitionCanBeCorrectedBeforeRetryingCompletion() {
        group.configure(7,true);
        classes.saveAndFlush(group);
        finance.setTeacherRate("teacher", 90_000);
        assertThatThrownBy(() -> finance.recordDeliveredLesson(75L, group.getId(), "teacher", DAY))
                .isInstanceOf(FinanceException.class).hasMessageContaining("mức học phí");
        assertNothingDelivered();
        finance.setPlan(enrollment, "LESSON", 120_000);
        finance.recordDeliveredLesson(75L, group.getId(), "teacher", DAY);
        var ledger = report.dashboard(null);
        assertThat(ledger.stats().billed()).isEqualTo(120_000);
        assertThat(ledger.stats().earned()).isEqualTo(90_000);
    }

    @Test
    void deliveryUsesOnlySubstituteAndSnapshotsFeesAcrossRateChanges() {
        group.configure(7,true);
        classes.saveAndFlush(group);
        finance.setPlan(enrollment, "LESSON", 120_000);
        finance.setTeacherRate("usual", 75_000);
        finance.setTeacherRate("substitute", 90_000);
        finance.recordDeliveredLesson(72L, group.getId(), "substitute", DAY);
        finance.setTeacherRate("substitute", 95_000);
        finance.setPlan(enrollment, "LESSON", 130_000);
        finance.recordDeliveredLesson(72L, group.getId(), "substitute", DAY);
        assertThatThrownBy(() -> finance.recordDeliveredLesson(72L, group.getId(), "usual", DAY))
                .isInstanceOf(FinanceException.class);
        var ledger = report.dashboard(null);
        assertThat(ledger.charges()).singleElement().satisfies(fee -> {
            assertThat(fee.enrollmentId()).isEqualTo(enrollment);
            assertThat(fee.lessonId()).isEqualTo(72L);
            assertThat(fee.date()).isEqualTo(DAY);
            assertThat(fee.amount()).isEqualTo(120_000L);
        });
        assertThat(ledger.wages()).containsExactly(
                new FinanceReport.Wage(72L, group.getCode(), "substitute", DAY, 90_000, null));
        assertThat(ledger.stats().unpaidWages()).isEqualTo(90_000);
        assertThat(ledger.stats().cashFlow()).isZero();

        assertThatThrownBy(() -> finance.payWage(72L, DAY.minusDays(1))).isInstanceOf(FinanceException.class);
        finance.payWage(72L, DAY.plusDays(1));
        assertThatThrownBy(() -> finance.payWage(72L, DAY.plusDays(2))).isInstanceOf(FinanceException.class);
        var april = report.dashboard(YearMonth.from(DAY)).stats();
        assertThat(april.costs()).isEqualTo(90_000);
        assertThat(april.cashFlow()).isZero();
        assertThat(april.unpaidWages()).isZero();
        assertThat(report.dashboard(YearMonth.from(DAY).plusMonths(1)).stats().cashFlow()).isEqualTo(-90_000);

        finance.recordDeliveredLesson(73L, group.getId(), "substitute", DAY);
        assertThat(report.dashboard(null).charges()).extracting(FinanceReport.Charge::amount)
                .containsExactly(130_000L, 120_000L);
        assertThat(report.dashboard(null).stats().unpaidWages()).isEqualTo(95_000);
    }

    @Test
    void concurrentReceiptsCannotSpendTheSameRemainingBalance() throws Exception {
        finance.setPlan(enrollment, "COURSE", 800_000);
        finance.charge(enrollment, DAY, "COURSE", 800_000);
        long id = report.dashboard(null).charges().getFirst().id();
        var start = new CyclicBarrier(2);
        Callable<Boolean> collect = () -> {
            start.await(10, TimeUnit.SECONDS);
            try {
                finance.receive(id, 500_000, DAY, UUID.randomUUID());
                return true;
            } catch (FinanceException rejected) {
                assertThat(rejected.getMessage()).contains("vượt quá");
                return false;
            }
        };
        try (var workers = Executors.newFixedThreadPool(2)) {
            var attempts = workers.invokeAll(List.of(collect, collect));
            assertThat(List.of(attempts.getFirst().get(), attempts.getLast().get()))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(report.dashboard(null).stats().outstanding()).isEqualTo(300_000);
    }

    private void assertNothingDelivered() {
        var ledger = report.dashboard(null);
        assertThat(ledger.wages()).isEmpty();
        assertThat(ledger.charges()).isEmpty();
    }
}
