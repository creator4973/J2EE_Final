package vn.edu.center.staff;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers={StaffLanding.class,GoogleAdmin.class},
    properties={"GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET=", "center.seed=false"})
@Import(SecurityConfiguration.class)
class GoogleDisabledTest {
    @TestConfiguration @EnableWebSecurity static class WebSecurity {}
    @MockitoBean JdbcClient client;
    @MockitoBean StaffDirectory staff;
    @MockitoBean UserDetailsService users;

    @Test void lecturerCanUseLocalPasswordWithoutGoogle(@Autowired WebApplicationContext context,
            @Autowired PasswordEncoder passwords) throws Exception {
        var mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/login")).andExpect(status().isOk())
            .andExpect(content().string(containsString("class=\"art\"")))
            .andExpect(content().string(not(containsString("/oauth2/authorization/google"))));
        mvc.perform(get("/admin/staff/google").with(user("admin").roles("ADMIN")))
            .andExpect(status().isForbidden());
        when(users.loadUserByUsername("teacher")).thenReturn(User.withUsername("teacher")
            .password(passwords.encode("test-only")).roles("TEACHER").build());
        mvc.perform(post("/login").with(csrf()).param("username","teacher").param("password","test-only"))
            .andExpect(redirectedUrl("/staff"));
    }
}
