package vn.edu.center;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.center.domain.*;
import vn.edu.center.finance.FinanceService;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Check MySQL-specific invariants and the shared leave/cover/pay workflow on InnoDB.
// Each test rolls back its own example data. The demo seed and tables remain.
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
@Transactional
class MySqlIT extends IntegratedWorkflowTest {
    @Autowired FinanceService finance;

    @Override
    @Test
    @Transactional
    void phoneInLeavePartialTuitionAndSubstitutePayShareRealAccountsAndDatabase() throws Exception {
        super.phoneInLeavePartialTuitionAndSubstitutePayShareRealAccountsAndDatabase();
    }

    @Test void mysqlEnforcesRelationships() throws Exception {
        try (var connection = db.getDataSource().getConnection()) {
            var metadata = connection.getMetaData();
            assertThat(metadata.getDatabaseProductName()).isEqualTo("MySQL");
            assertThat(connection.getCatalog()).matches("j2eetest[a-f0-9]{32}");
            System.out.println("MySQL: " + metadata.getDatabaseProductVersion() + "; " + metadata.getDriverVersion());
        }
        assertThat(db.queryForObject("select count(*) from information_schema.referential_constraints " +
                "where constraint_schema = database()", Integer.class)).isGreaterThanOrEqualTo(25);
        assertThatThrownBy(() -> db.update("insert into finance_receipts(charge_id,request_id,received_on,amount) " +
                "values(-1,?,current_date,50000)",UUID.randomUUID().toString()))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("fk_finance_receipts_charge_id");
        db.update("insert into guardians(full_name,phone) values('Người giám hộ','0900000002')");
        long guardian = db.queryForObject("select id from guardians where phone='0900000002'",Long.class);
        assertThatThrownBy(() -> db.update("insert into guardian_students(guardian_id,student_id,relationship) " +
                "values(?,-1,'Mẹ')",guardian))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("fk_guardian_students_student_id");
    }

    @Test void billingKeysAndRetries() {
        var day=LocalDate.of(2025,1,2);
        var student=students.save(new Student("MYSQL-S","Học viên thử"));
        var group=classes.save(new StudyClass("MYSQL-C","Toán 9"));
        long enrollment=enrollments.save(new Enrollment(student,group,day.minusDays(1),null)).getId();
        finance.setPlan(enrollment,"MONTH",800000);
        finance.charge(enrollment,day,"MONTH",800000);
        finance.charge(enrollment,day.plusMonths(1),"MONTH",800000);
        long charge=db.queryForObject("select id from finance_charges where enrollment_id=? and charged_on=?",
                Long.class,enrollment,day);
        var requestId=UUID.randomUUID();
        finance.receive(charge,300000,day,requestId);
        finance.receive(charge,300000,day,requestId);
        assertThat(db.queryForObject("select sum(amount) from finance_receipts where charge_id=?",Long.class,charge))
                .isEqualTo(300000);
        var expenseId=UUID.randomUUID();
        finance.addExpense("Tài liệu",20000,day,expenseId);
        finance.addExpense("Tài liệu",20000,day,expenseId);
        assertThat(db.queryForObject("select count(*) from finance_expenses where request_id=?",Integer.class,
                expenseId.toString())).isEqualTo(1);
        finance.setPlan(enrollment,"COURSE",900000);
        finance.charge(enrollment,day,"COURSE",900000);
        assertThat(db.queryForList("select billing_key from finance_charges where enrollment_id=?",String.class,enrollment))
                .containsExactlyInAnyOrder("MONTH:2025-1","MONTH:2025-2","COURSE");
        for (String mode : new String[]{"MONTH","COURSE"}) {
            assertThatThrownBy(() -> db.update("insert into finance_charges(enrollment_id,charged_on,mode,amount) values(?,?,?,?)",
                    enrollment,day.plusDays(3),mode,800000)).isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test void staffCanUseTheDashboardAndNoticeScopes() throws Exception {
        var admin=StaffTestLogin.as(mvc,"demo-admin");
        mvc.perform(get("/").session(admin)).andExpect(status().isOk());
        mvc.perform(post("/notice").session(admin).with(csrf()).param("body","Đổi phòng học"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/notice").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Đổi phòng học")));
        var id=db.queryForObject("select min(id) from study_classes",Long.class);
        mvc.perform(get("/notice").session(admin).param("classId",id.toString())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Đổi phòng học"))));
    }

    @Test void weeklyGenerationAttendanceAndCompletionAreRepeatable() throws Exception {
        var day=LocalDate.of(2025,1,2);
        var student=students.save(new Student("WEEK-S","Học viên thử"));
        var group=classes.save(new StudyClass("WEEK-C","Lớp theo tuần"));
        var enrollment=enrollments.save(new Enrollment(student,group,day.minusDays(1),null)).getId();
        assignments.assign(group.getId(),"demo-teacher","LEAD");
        var teacher=StaffTestLogin.as(mvc,"demo-teacher");
        for(int i=0;i<2;i++) {
            mvc.perform(post("/teaching/generate").session(teacher).with(csrf()).param("classId",group.getId().toString())
                .param("firstDate",day.toString()).param("weeks","2").param("startTime","18:00"))
                .andExpect(status().is3xxRedirection());
        }
        var lessons=db.queryForList("select id from teaching_lessons where class_id=? order by lesson_date",
                Long.class,group.getId());
        assertThat(lessons).hasSize(2);
        var id=lessons.getFirst();
        for(String mark: new String[]{"PRESENT","LATE"}) {
            mvc.perform(post("/teaching/"+id+"/attendance").session(teacher).with(csrf())
                .param("enrollmentId",enrollment.toString()).param("mark",mark)).andExpect(status().is3xxRedirection());
        }
        assertThat(db.queryForList("select mark from teaching_attendance where lesson_id=?",String.class,id))
                .containsExactly("LATE");
        mvc.perform(post("/teaching/"+id+"/homework").session(teacher).with(csrf()).param("title","Toán về nhà")
                .param("dueDate",day.plusDays(1).toString())).andExpect(status().is3xxRedirection());
        var task=db.queryForObject("select id from teaching_homework where lesson_id=?",Long.class,id);
        for(int i=0;i<2;i++) {
            mvc.perform(post("/teaching/"+id+"/homework/"+task+"/done").session(teacher).with(csrf())
                .param("enrollmentId",enrollment.toString())).andExpect(status().is3xxRedirection());
        }
        assertThat(db.queryForObject("select count(*) from teaching_done where homework_id=?",Integer.class,task))
                .isEqualTo(1);
    }
}
