package vn.edu.center;
import org.junit.jupiter.api.Test;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties = "center.seed=true")
@AutoConfigureMockMvc
class AccessTest {
    @Autowired MockMvc mvc;
    @Test void anonymousVisitorsCannotReadStudentOverview() throws Exception {
        mvc.perform(get("/")).andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
    }

    @Test
    void teachersCannotReadTheAdminOverview() throws Exception {
        mvc.perform(get("/").session(StaffTestLogin.as(mvc,"demo-teacher"))).andExpect(status().isForbidden());
    }

    @Test
    void demoTeacherCanSignInWithStoredPassword() throws Exception {
        mvc.perform(post("/login").with(csrf()).param("username", "demo-teacher")
            .param("password", "Demo-Center-146!"))
            .andExpect(redirectedUrl("/staff"));
    }

    @Test
    void invalidPasswordCannotSignIn() throws Exception {
        mvc.perform(post("/login").with(csrf()).param("username", "demo-teacher")
            .param("password", "invalid"))
            .andExpect(redirectedUrl("/login?error"));
    }
}
