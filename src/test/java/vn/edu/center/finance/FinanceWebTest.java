package vn.edu.center.finance;

import java.math.BigInteger;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.edu.center.MySqlTestSchema;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.edu.center.domain.*;
import vn.edu.center.StaffTestLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties="center.seed=true")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class FinanceWebTest {
    private static final String FINANCE = "/admin/finance";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired StudentRepository students;
    @Autowired StudyClassRepository classes;
    @Autowired EnrollmentRepository enrollments;
    @Autowired FinanceService finance;

    @Test
    void anonymousAndNonAdminRequestsCannotReadOrWriteFinance() throws Exception {
        mvc.perform(get(FINANCE)).andExpect(redirectedUrl("/login"));
        mvc.perform(get(FINANCE).session(StaffTestLogin.as(mvc,"demo-teacher"))).andExpect(status().isForbidden());
        mvc.perform(post(FINANCE + "/rates").param("teacher", "teacher").param("amount", "100000"))
                .andExpect(status().isForbidden());
        mvc.perform(post(FINANCE + "/rates").session(StaffTestLogin.as(mvc,"demo-teacher")).with(csrf())
                        .param("teacher", "teacher").param("amount", "100000"))
                .andExpect(status().isForbidden());
        assertThat(db.queryForObject("select count(*) from finance_teacher_rates where teacher = 'teacher'", Long.class)).isZero();
    }

    @Test
    void courseBillAndPartialReceiptSurviveRetriesAndRejectOverpayment() throws Exception {
        var student = students.save(new Student("HV-TEST", "Học viên mẫu"));
        var group = classes.save(new StudyClass("LOP-TEST", "Lớp minh họa"));
        String enrollmentId = enrollments.save(new Enrollment(student, group, LocalDate.of(2025,1,1), null)).getId().toString();
        submit(post(FINANCE + "/plans").param("enrollmentId", enrollmentId)
                .param("mode", "COURSE").param("amount", "800000")).andExpect(flash().attributeExists("notice"));
        submit(post(FINANCE + "/charges").param("enrollmentId", enrollmentId).param("date", "2025-02-01")
                .param("mode", "COURSE").param("amount", "800000"))
                .andExpect(flash().attributeExists("notice"));
        submit(post(FINANCE + "/charges").param("enrollmentId", enrollmentId).param("date", "2025-02-02")
                .param("mode", "COURSE").param("amount", "800000")).andExpect(flash().attributeExists("error"));
        submit(post(FINANCE + "/plans").param("enrollmentId", enrollmentId)
                .param("mode", "MONTH").param("amount", "400000")).andExpect(flash().attributeExists("notice"));
        submit(post(FINANCE + "/charges").param("enrollmentId", enrollmentId).param("date", "2025-02-01")
                .param("mode", "COURSE").param("amount", "800000")).andExpect(flash().attributeExists("error"));
        String chargeId = db.queryForObject("select id from finance_charges", Long.class).toString();
        assertThat(db.queryForObject("select amount from finance_charges", Long.class)).isEqualTo(800_000L);

        String requestId = UUID.randomUUID().toString();
        receipt(chargeId, "300000", requestId).andExpect(flash().attributeExists("notice"));
        receipt(chargeId, "300000", requestId).andExpect(flash().attributeExists("notice"));
        receipt(chargeId, "100000", requestId).andExpect(flash().attributeExists("error"));
        receipt(chargeId, "500001", UUID.randomUUID().toString()).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForList("select amount from finance_receipts where charge_id = ?", Long.class,
                Long.valueOf(chargeId))).containsExactly(300_000L);

        var page = mvc.perform(admin(get(FINANCE).param("month", "2025-02")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("HV-TEST")))
                .andExpect(content().string(containsString("500.000")))
                .andExpect(content().string(containsString("name=\"requestId\"")))
                .andReturn().getModelAndView();
        var stats = (FinanceReport.Stats) page.getModel().get("stats");
        assertThat(stats.billed()).isEqualTo(BigInteger.valueOf(800_000));
        assertThat(stats.collected()).isEqualTo(BigInteger.valueOf(300_000));
        assertThat(stats.outstanding()).isEqualTo(BigInteger.valueOf(500_000));
        assertThat(stats.cashFlow()).isEqualTo(BigInteger.valueOf(300_000));

        receipt(chargeId, "500000", UUID.randomUUID().toString()).andExpect(flash().attributeExists("notice"));
        receipt(chargeId, "1", UUID.randomUUID().toString()).andExpect(flash().attributeExists("error"));
        var settled = stats("2025-02");
        assertThat(settled.outstanding()).isZero();
        assertThat(settled.collected()).isEqualTo(BigInteger.valueOf(800_000));
    }

    @Test
    void adminConfiguresAndPaysTheTeacherWhoDeliveredTheLesson() throws Exception {
        var group = new StudyClass("FIN-ONE", "Lớp kèm");
        group.configure(7,true);
        group = classes.save(group);
        var student = students.save(new Student("FIN-TEST", "Học viên mẫu"));
        var enrollment = enrollments.save(new Enrollment(student, group, LocalDate.of(2025,1,1), null));
        submit(post(FINANCE + "/rates").param("teacher", "substitute").param("amount", "150000"))
                .andExpect(flash().attributeExists("notice"));
        submit(post(FINANCE + "/plans").param("enrollmentId", enrollment.getId().toString())
                .param("mode", "LESSON").param("amount", "240000"))
                .andExpect(flash().attributeExists("notice"));
        submit(post(FINANCE + "/charges").param("enrollmentId", enrollment.getId().toString())
                .param("mode", "LESSON").param("amount", "240000").param("date", "2025-05-02"))
                .andExpect(flash().attributeExists("error"));
        finance.recordDeliveredLesson(51L, group.getId(), "substitute", LocalDate.of(2025, 5, 2));
        mvc.perform(admin(get(FINANCE)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("substitute")))
                .andExpect(content().string(containsString("240.000")))
                .andExpect(content().string(containsString("action=\"/admin/finance/wages/51/pay\"")));
        submit(post(FINANCE + "/wages/51/pay").param("date", "2025-05-04"))
                .andExpect(flash().attributeExists("notice"));
        var paid = stats("2025-05");
        assertThat(paid.wagesPaid()).isEqualTo(150_000);
        assertThat(paid.unpaidWages()).isZero();
        assertThat(paid.billed()).isEqualTo(240_000);
        assertThat(paid.collected()).isZero();
    }

    @Test
    void invalidRateAndUnknownChargeLeaveNoRows() throws Exception {
        submit(post(FINANCE + "/rates").param("teacher", "teacher").param("amount", "-1"))
                .andExpect(flash().attributeExists("error"));
        submit(post(FINANCE + "/rates").param("teacher", "teacher").param("amount", "3.5"))
                .andExpect(flash().attributeExists("error"));
        submit(post(FINANCE + "/expenses").param("description", "Giấy in")
                .param("date", "2025-02-31").param("amount", "1000").param("requestId", UUID.randomUUID().toString()))
                .andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("select count(*) from finance_expenses", Long.class)).isZero();
        receipt("987654", "10000", UUID.randomUUID().toString()).andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("select count(*) from finance_teacher_rates", Long.class)).isZero();
        assertThat(db.queryForObject("select count(*) from finance_receipts", Long.class)).isZero();
    }

    @Test
    void expenseIsIncurredInMarchButCashLeavesInApril() throws Exception {
        String requestId = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            submit(post(FINANCE + "/expenses").param("description", "Giấy in")
                    .param("date", "2025-03-30").param("amount", "45000").param("requestId", requestId))
                    .andExpect(flash().attributeExists("notice"));
        }
        long id = db.queryForObject("select id from finance_expenses", Long.class);
        assertThat(stats("2025-03").unpaidExpenses()).isEqualTo(BigInteger.valueOf(45_000));
        submit(post(FINANCE + "/expenses/{id}/pay", id).param("date", "2025-04-01"))
                .andExpect(flash().attributeExists("notice"));
        var march = stats("2025-03");
        assertThat(march.costs()).isEqualTo(BigInteger.valueOf(45_000));
        assertThat(march.cashFlow()).isZero();
        var april = stats("2025-04");
        assertThat(april.costs()).isZero();
        assertThat(april.cashFlow()).isEqualTo(BigInteger.valueOf(-45_000));
        assertThat(april.unpaidExpenses()).isZero();
    }

    private FinanceReport.Stats stats(String month) throws Exception {
        var page = mvc.perform(admin(get(FINANCE).param("month", month)))
                .andExpect(status().isOk()).andReturn().getModelAndView();
        return (FinanceReport.Stats) page.getModel().get("stats");
    }

    private ResultActions receipt(String chargeId, String amount, String requestId) throws Exception {
        return submit(post(FINANCE + "/receipts").param("chargeId", chargeId).param("amount", amount)
                .param("date", "2025-02-08").param("requestId", requestId));
    }

    private ResultActions submit(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(admin(request)).andExpect(status().is3xxRedirection());
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder request) throws Exception {
        return request.session(StaffTestLogin.as(mvc,"demo-admin")).with(csrf());
    }
}
