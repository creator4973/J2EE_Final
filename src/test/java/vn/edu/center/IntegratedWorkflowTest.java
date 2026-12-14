package vn.edu.center;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.center.domain.*;
import vn.edu.center.staff.StaffAssignments;
import vn.edu.center.staff.StaffDirectory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties={"center.seed=true", "center.integration-test=true"})
@AutoConfigureMockMvc
class IntegratedWorkflowTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired StudentRepository students;
    @Autowired StudyClassRepository classes;
    @Autowired EnrollmentRepository enrollments;
    @Autowired StaffAssignments assignments;
    @Autowired StaffDirectory staff;

    @Test void phoneInLeavePartialTuitionAndSubstitutePayShareRealAccountsAndDatabase() throws Exception {
        var day=LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1);
        var group=classes.save(new StudyClass("X-WORKFLOW","Lớp tích hợp"));
        var student=students.save(new Student("X-STUDENT","Học viên tích hợp"));
        var other=students.save(new Student("X-OTHER","Học viên khác"));
        var e=enrollments.save(new Enrollment(student,group,day.minusDays(5),null)).getId().toString();
        db.update("insert into guardians(full_name,phone) values('Mẹ mẫu','0900000000'),('Người khác','0900000001')");
        long guardian=db.queryForObject("select id from guardians where phone='0900000000'",Long.class);
        long wrong=db.queryForObject("select id from guardians where phone='0900000001'",Long.class);
        db.update("insert into guardian_students(guardian_id,student_id,relationship) values(?,?,'Mẹ')",guardian,student.getId());
        db.update("insert into guardian_students(guardian_id,student_id,relationship) values(?,?,'Mẹ')",wrong,other.getId());
        staff.create("demo-cover","Thầy dạy thay","Demo-Center-146!","TEACHER");
        assignments.assign(group.getId(),"demo-teacher","LEAD");
        var admin=StaffTestLogin.as(mvc,"demo-admin");
        var teacher=StaffTestLogin.as(mvc,"demo-teacher");
        var substitute=StaffTestLogin.as(mvc,"demo-cover");
        submit(admin,"/teaching/generate","classId",group.getId().toString(),"firstDate",day.toString(),"startTime","17:00","weeks","2","teacher","demo-teacher");
        long id=db.queryForObject("select id from teaching_lessons where class_id=? and lesson_date=?",Long.class,group.getId(),day);
        long later=db.queryForObject("select id from teaching_lessons where class_id=? and lesson_date=?",Long.class,group.getId(),day.plusWeeks(1));
        String lesson="/teaching/"+id;
        mvc.perform(get(lesson).session(admin)).andExpect(status().isOk()).andExpect(content().string(containsString("Mẹ mẫu")));
        mvc.perform(post(lesson+"/leave").session(admin).with(csrf()).param("enrollmentId",e).param("guardianId",""+wrong).param("reason","Nhầm người")).andExpect(status().isForbidden());
        submit(admin,lesson+"/leave","enrollmentId",e,"guardianId",""+guardian,"reason","Gia đình gọi xin nghỉ");
        assertThat(db.queryForObject("select leave_guardian_id from teaching_attendance where lesson_id=?",Long.class,id)).isEqualTo(guardian);
        submit(teacher,lesson+"/decide-leave","enrollmentId",e,"approved","true");
        submit(admin,"/admin/finance/plans","enrollmentId",e,"mode","COURSE","amount","800000");
        submit(admin,"/admin/finance/charges","enrollmentId",e,"date",day.toString(),"mode","COURSE","amount","800000");
        long charge=db.queryForObject("select id from finance_charges where enrollment_id=?",Long.class,Long.valueOf(e));
        submit(admin,"/admin/finance/receipts","chargeId",""+charge,"amount","300000","date",day.toString(),"requestId",UUID.randomUUID().toString());
        submit(admin,"/admin/finance/rates","teacher","demo-cover","amount","150000");
        submit(teacher,lesson+"/cover","reason","Có việc đột xuất");
        submit(admin,"/admin/teaching/"+id+"/cover","username","demo-cover","role","SUBSTITUTE");
        mvc.perform(get("/teaching/"+later).session(substitute)).andExpect(status().isForbidden());
        submit(substitute,lesson+"/complete");
        mvc.perform(post(lesson+"/complete").session(substitute).with(csrf())).andExpect(status().isConflict());
        assertThat(db.queryForList("select teacher from finance_wages where lesson_id=?",String.class,id)).containsExactly("demo-cover");
        assertThat(db.queryForObject("select teacher from teaching_lessons where id=?",String.class,later)).isEqualTo("demo-teacher");
        mvc.perform(get("/admin/finance").param("month",day.toString().substring(0,7)).session(admin)).andExpect(status().isOk())
            .andExpect(content().string(containsString("500.000")));
    }

    private void submit(MockHttpSession session,String route,String... fields) throws Exception {
        var request=post(route).session(session).with(csrf());
        for(int i=0;i<fields.length;i+=2) request.param(fields[i],fields[i+1]);
        mvc.perform(request).andExpect(status().is3xxRedirection());
    }
}
