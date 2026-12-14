package vn.edu.center;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.center.domain.StudentRepository;
import vn.edu.center.domain.StudyClassRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties = "center.seed=true")
@AutoConfigureMockMvc
class RosterTest {
    @Autowired MockMvc mvc;
    @Autowired StudentRepository students;
    @Autowired StudyClassRepository classes;
    @Autowired JdbcClient db;

    @Test void enrollmentRecordsEffectiveDate() throws Exception {
        var session=StaffTestLogin.as(mvc,"demo-admin");
        long student=students.findAll().stream().filter(s->s.getCode().equals("HV03")).findFirst().orElseThrow().getId();
        long group=classes.findAll().stream().filter(c->c.getCode().equals("ANH-07")).findFirst().orElseThrow().getId();
        mvc.perform(post("/enrollments").session(session).with(csrf())
            .param("studentId",Long.toString(student)).param("classId",Long.toString(group))
            .param("startDate","2026-12-16"))
            .andExpect(redirectedUrl("/enrollments"));
        assertThat(db.sql("SELECT start_date FROM enrollments WHERE student_id=:s AND study_class_id=:c")
            .param("s",student).param("c",group).query(java.time.LocalDate.class).single().toString()).isEqualTo("2026-12-16");
    }

    @Test void sameGuardianCanBeLinkedToTwoStudentsAndEditedOnce() throws Exception {
        var session=StaffTestLogin.as(mvc,"demo-admin");
        mvc.perform(post("/admin/guardians").session(session).with(csrf()).param("fullName","Nguyễn Liên (mẫu)")
            .param("phone","0900000000").param("email","lien@example.invalid")).andExpect(redirectedUrl("/admin/guardians"));
        String id=db.sql("SELECT id FROM guardians WHERE email='lien@example.invalid'").query(Long.class).single().toString();
        for (var s : students.findAll().stream().limit(2).toList()) {
            mvc.perform(post("/admin/guardians/link").session(session).with(csrf())
                .param("guardianId",id).param("studentId",s.getId().toString()).param("relationship","Mẹ")
                .param("primaryContact","true")).andExpect(redirectedUrl("/admin/guardians"));
        }
        mvc.perform(post("/admin/guardians").session(session).with(csrf()).param("id",id).param("fullName","Nguyễn Liên (mẫu)")
            .param("phone","0900000001").param("email","lien@example.invalid")).andExpect(redirectedUrl("/admin/guardians"));
        assertThat(db.sql("SELECT COUNT(*) FROM guardian_students l JOIN guardians g ON g.id=l.guardian_id WHERE g.phone='0900000001'")
            .query(Long.class).single()).isEqualTo(2L);
    }
}
