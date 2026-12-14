package vn.edu.center.notice;

import java.util.Optional;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.edu.center.MySqlTestSchema;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties = "spring.sql.init.schema-locations=classpath:schema.sql,classpath:notice.sql")
@Transactional
class NoticeWebTest {
    private static final String USER = UUID.randomUUID().toString();
    private final RequestPostProcessor admin = role("ADMIN", USER);
    private final RequestPostProcessor teacher = role("TEACHER", USER);
    @Autowired JdbcClient db;
    MockMvc mvc;
    String own, other;

    @TestConfiguration
    static class Scope {
        @Bean @Primary
        NoticeAssignments testNoticeAssignments(JdbcClient db) {
            return (id, username) -> USER.equals(username) && db.sql(
                    "SELECT COUNT(*) FROM study_classes WHERE id = ? AND code = 'NT-A'")
                    .param(id).query(Long.class).single() == 1;
        }
    }

    private static RequestPostProcessor role(String role, String username) {
        return request -> {
            request.setUserPrincipal(() -> username);
            request.addUserRole(role);
            return request;
        };
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        own = addClass("NT-A");
        other = addClass("NT-B");
    }

    private String addClass(String code) {
        db.sql("INSERT INTO study_classes (code, name) VALUES (?, ?)").param(code).param(code).update();
        return db.sql("SELECT id FROM study_classes WHERE code = ?").param(code).query(Long.class).single().toString();
    }

    @Test
    void anonymousCannotReadOrPublish() throws Exception {
        mvc.perform(get("/notice")).andExpect(status().isForbidden());
        mvc.perform(post("/notice").param("body", "Thông báo")).andExpect(status().isForbidden());
    }

    @Test
    void missingAdapterBlocksEvenAnAdmin() throws Exception {
        MockMvc missing = MockMvcBuilders.standaloneSetup(new NoticeController(db, Optional.empty())).build();
        missing.perform(get("/notice").with(admin)).andExpect(status().isForbidden());
        missing.perform(post("/notice").with(admin).param("body", "Tin")).andExpect(status().isForbidden());
        missing.perform(post("/notice/1/edit").with(teacher).param("classId", own).param("body", "Tin"))
                .andExpect(status().isForbidden());
        missing.perform(post("/notice/1/delete").with(admin)).andExpect(status().isForbidden());
    }

    @Test
    void assignmentAloneCannotAdmitAnAssistant() throws Exception {
        var assistant = role("ASSISTANT", USER);
        mvc.perform(post("/notice").with(assistant).param("classId", own).param("body", "Tin"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/notice").with(assistant).param("classId", own)).andExpect(status().isForbidden());
    }

    @Test
    void teachersCannotPublishForCenterOtherClassOrWithoutAssignment() throws Exception {
        mvc.perform(post("/notice").with(teacher).param("body", "Tin")).andExpect(status().isForbidden());
        mvc.perform(post("/notice").with(teacher).param("classId", other).param("body", "Tin"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/notice").with(role("TEACHER", UUID.randomUUID().toString()))
                .param("classId", own).param("body", "Tin")).andExpect(status().isForbidden());
        mvc.perform(get("/notice").with(teacher).param("classId", other)).andExpect(status().isForbidden());
        mvc.perform(get("/notice").with(role("TEACHER", UUID.randomUUID().toString())))
                .andExpect(status().isForbidden());
        assertThat(db.sql("SELECT COUNT(*) FROM notices").query(Long.class).single()).isZero();
    }

    @Test
    void blankAndOversizedNoticesAreRejected() throws Exception {
        for (String body : new String[]{"   ", "x".repeat(1001)}) {
            mvc.perform(post("/notice").with(admin).param("body", body))
                    .andExpect(flash().attributeExists("error"));
        }
        assertThat(db.sql("SELECT COUNT(*) FROM notices").query(Long.class).single()).isZero();
    }

    @Test
    void databaseRejectsUnknownClassAndBlankText() {
        assertThatThrownBy(() -> db.sql("INSERT INTO notices (study_class_id, body) VALUES (-1, 'Tin')").update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> db.sql("INSERT INTO notices (body) VALUES (' ')").update())
                .rootCause().isInstanceOfSatisfying(SQLException.class,
                        sql -> assertThat(sql.getErrorCode()).isEqualTo(3819));
    }

    @Test
    void adminCanPublishToCenterAndAnyClassButNotAnUnknownOne() throws Exception {
        mvc.perform(post("/notice").with(admin).param("classId", "-1").param("body", "Tin"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/notice").with(admin).param("body", "  Tin chung  "))
                .andExpect(redirectedUrl("/notice")).andExpect(flash().attributeExists("notice"));
        mvc.perform(post("/notice").with(admin).param("classId", other).param("body", "Tin lớp B"))
                .andExpect(redirectedUrl("/notice?classId=" + other));
        mvc.perform(get("/notice").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tin chung")))
                .andExpect(content().string(not(containsString("Tin lớp B"))));
        mvc.perform(get("/notice").with(admin).param("classId", other))
                .andExpect(content().string(containsString("Tin lớp B")));
        assertThat(db.sql("SELECT body FROM notices ORDER BY id").query(String.class).list())
                .containsExactly("Tin chung", "Tin lớp B");
    }

    @Test
    void assignedTeacherCanPublishEscapedTextOnlyOnTheirBoard() throws Exception {
        mvc.perform(post("/notice").with(teacher).param("classId", own).param("body", "<b>Đổi giờ</b>"))
                .andExpect(redirectedUrl("/notice?classId=" + own)).andExpect(flash().attributeExists("notice"));
        mvc.perform(get("/notice").with(teacher)).andExpect(status().isOk())
                .andExpect(content().string(containsString("NT-A")))
                .andExpect(content().string(not(containsString("NT-B"))));
        mvc.perform(get("/notice").with(teacher).param("classId", own)).andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;b&gt;Đổi giờ&lt;/b&gt;")))
                .andExpect(content().string(not(containsString("<b>Đổi giờ</b>"))));
    }

    @Test
    void teacherCanEditAndWithdrawAnAssignedClassNotice() throws Exception {
        mvc.perform(post("/notice").with(teacher).param("classId", own).param("body", "Tin cũ"));
        long id = db.sql("SELECT id FROM notices").query(Long.class).single();
        mvc.perform(post("/notice/{id}/edit", id).with(teacher).param("classId", own).param("body", "Tin mới"))
                .andExpect(redirectedUrl("/notice?classId=" + own));
        assertThat(db.sql("SELECT body FROM notices").query(String.class).single()).isEqualTo("Tin mới");
        mvc.perform(post("/notice/{id}/delete", id).with(teacher).param("classId", own))
                .andExpect(redirectedUrl("/notice?classId=" + own));
        assertThat(db.sql("SELECT COUNT(*) FROM notices").query(Long.class).single()).isZero();
    }

    @Test
    void adminCanEditAndWithdrawCenterNotice() throws Exception {
        mvc.perform(post("/notice").with(admin).param("body", "Tin chung"));
        long id = db.sql("SELECT id FROM notices").query(Long.class).single();
        mvc.perform(post("/notice/{id}/edit", id).with(admin).param("body", "Cập nhật"))
                .andExpect(redirectedUrl("/notice"));
        assertThat(db.sql("SELECT body FROM notices").query(String.class).single()).isEqualTo("Cập nhật");
        mvc.perform(post("/notice/{id}/delete", id).with(admin)).andExpect(redirectedUrl("/notice"));
        assertThat(db.sql("SELECT COUNT(*) FROM notices").query(Long.class).single()).isZero();
    }

    @Test
    void aClassAssignmentDoesNotAuthorizeANameOrIdFromAnotherBoard() throws Exception {
        mvc.perform(post("/notice").with(admin).param("body", "Tin chung"));
        mvc.perform(post("/notice").with(admin).param("classId", other).param("body", "Tin lớp B"));
        mvc.perform(get("/notice").with(teacher).param("classId", own)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Tin chung"))))
                .andExpect(content().string(not(containsString("Tin lớp B"))));
        for (long id : db.sql("SELECT id FROM notices").query(Long.class).list()) {
            for (String action : new String[]{"edit", "delete"}) {
                mvc.perform(post("/notice/{id}/{action}", id, action).with(teacher).param("classId", own)
                        .param("body", "Thay đổi")).andExpect(status().isNotFound());
                mvc.perform(post("/notice/{id}/{action}", id, action).with(teacher).param("classId", other)
                        .param("body", "Thay đổi")).andExpect(status().isForbidden());
                mvc.perform(post("/notice/{id}/{action}", id, action).with(teacher)
                        .param("body", "Thay đổi")).andExpect(status().isForbidden());
            }
        }
        assertThat(db.sql("SELECT body FROM notices ORDER BY id").query(String.class).list())
                .containsExactly("Tin chung", "Tin lớp B");
    }
}
