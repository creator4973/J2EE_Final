package vn.edu.center.staff;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.center.MySqlTestSchema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties={"center.seed=false", "GOOGLE_CLIENT_ID=test-client", "GOOGLE_CLIENT_SECRET=test-secret"})
@AutoConfigureMockMvc
@Transactional
class GoogleStaffPermissionIT {
    @Autowired MockMvc mvc;
    @Autowired GoogleAccess access;
    @Autowired StaffDirectory staff;
    @Autowired JdbcTemplate db;

    @Test void aPasswordSessionLosesManagementAccessWhenTheStaffRecordChanges() throws Exception {
        staff.create("office", "Văn phòng", "local-test-only", "ADMIN");
        staff.create("co-mai", "Cô Mai", "local-test-only", "TEACHER");
        access.request("subject-1", "tutor@example.com");
        long entry = access.all().getFirst().id();
        var session = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                .param("username", "office").param("password", "local-test-only"))
                .andExpect(redirectedUrl("/staff")).andReturn().getRequest().getSession(false);
        String approvals = "/admin/staff/google";
        mvc.perform(get(approvals).session(session)).andExpect(status().isOk());
        mvc.perform(get("/admin/staff").session(session)).andExpect(status().isOk());

        db.update("UPDATE staff_accounts SET role='TEACHER' WHERE username='office'");
        mvc.perform(post(approvals + "/" + entry + "/approve").session(session).with(csrf())
                .param("username", "co-mai")).andExpect(status().isForbidden());
        assertThat(access.binding("subject-1", "tutor@example.com")).isEmpty();
        db.update("UPDATE staff_accounts SET role='ADMIN', enabled=false WHERE username='office'");
        mvc.perform(get(approvals).session(session)).andExpect(status().isForbidden());
        mvc.perform(post(approvals + "/" + entry + "/revoke").session(session).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/staff").session(session).with(csrf())
                .param("username", "newteacher").param("displayName", "Giáo viên")
                .param("password", "local-test-only").param("role", "TEACHER"))
                .andExpect(status().isForbidden());
        assertThat(staff.find("newteacher")).isEmpty();
        assertThat(access.all()).hasSize(1);
    }
}
