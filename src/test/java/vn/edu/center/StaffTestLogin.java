package vn.edu.center;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
public final class StaffTestLogin {
    public static MockHttpSession as(MockMvc mvc,String username) throws Exception {
        return (MockHttpSession) mvc.perform(post("/login").with(csrf()).param("username", username)
            .param("password","Demo-Center-146!")).andExpect(redirectedUrl("/staff"))
            .andReturn().getRequest().getSession(false);
    }
}
