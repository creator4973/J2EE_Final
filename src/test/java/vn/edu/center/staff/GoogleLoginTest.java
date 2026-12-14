package vn.edu.center.staff;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import java.util.List;
import java.util.Optional;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers={StaffLanding.class, GoogleAdmin.class}, properties = {"GOOGLE_CLIENT_ID=example-client", "GOOGLE_CLIENT_SECRET=example-stub", "center.seed=false"})
@Import(SecurityConfiguration.class)
class GoogleLoginTest {
    @TestConfiguration @EnableWebSecurity static class WebSecurity {}
    @MockitoBean JdbcClient client;
    @MockitoBean StaffDirectory staff;
    @MockitoBean GoogleAccess store;
    @Autowired GoogleLogin login;
    MockMvc mvc;
    @BeforeEach void setup(@Autowired WebApplicationContext context) {
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test void googleStartsWithPinnedHttpsRedirectAndPasswordFallback() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk())
            .andExpect(content().string(containsString("/oauth2/authorization/google")))
            .andExpect(content().string(containsString("name=\"password\"")));
        var location = mvc.perform(get("/oauth2/authorization/google")).andExpect(status().is3xxRedirection())
            .andReturn().getResponse().getRedirectedUrl();
        org.assertj.core.api.Assertions.assertThat(java.net.URLDecoder.decode(location,java.nio.charset.StandardCharsets.UTF_8))
            .startsWith("https://accounts.google.com/").contains("client_id=example-client")
            .contains("redirect_uri=https://j2ee-production-976c945b.up.railway.app/login/oauth2/code/google")
            .contains("state=", "nonce=", "response_type=code", "prompt=select_account").doesNotContain("example-stub");
    }

    @Test void onlyRealAdminsCanReadChangeOrRevokeBindings() throws Exception {
        var admin=user("quan-tri").roles("ADMIN");
        var demo=user("demo-admin").roles("ADMIN");
        var teacher=user("co-mai").roles("TEACHER");
        String page="/admin/staff/google";
        mvc.perform(get(page)).andExpect(status().is3xxRedirection());
        mvc.perform(get(page).with(demo)).andExpect(status().isForbidden());
        mvc.perform(get(page).with(teacher)).andExpect(status().isForbidden());
        mvc.perform(post(page+"/1/approve").with(admin).param("username","co-mai")).andExpect(status().isForbidden());
        mvc.perform(post(page+"/1/approve").with(teacher).with(csrf()).param("username","co-mai")).andExpect(status().isForbidden());
        mvc.perform(post(page+"/1/revoke").with(demo).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(store);
        when(staff.find("quan-tri")).thenReturn(Optional.of(
                new StaffDirectory.Account("quan-tri","Văn phòng","ADMIN",true)));
        when(store.all()).thenReturn(List.of(
            new GoogleAccess.Entry(1,"teacher@example.com",null,null,null),
            new GoogleAccess.Entry(2,"office@example.com","quan-tri","Văn phòng","ADMIN")));
        when(staff.list()).thenReturn(List.of(new StaffDirectory.Account("co-mai","Cô Mai","TEACHER",true),
            new StaffDirectory.Account("demo-admin","Mẫu","ADMIN",true),
            new StaffDirectory.Account("old-staff","Nghỉ dạy","TEACHER",false)));
        mvc.perform(get(page).with(admin)).andExpect(status().isOk())
            .andExpect(content().string(containsString("teacher@example.com")))
            .andExpect(content().string(containsString("Cô Mai")))
            .andExpect(content().string(containsString("Văn phòng")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("demo-admin"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("old-staff"))));
        when(store.approve(1,"co-mai")).thenReturn(true);
        mvc.perform(post(page+"/1/approve").with(admin).with(csrf()).param("username","co-mai"))
            .andExpect(redirectedUrl(page)).andExpect(flash().attributeExists("success"));
        verify(store).approve(1,"co-mai");
        when(store.revoke(1)).thenReturn(true);
        mvc.perform(post(page+"/1/revoke").with(admin).with(csrf())).andExpect(redirectedUrl(page));
        verify(store).revoke(1);
    }

    @Test void stalePasswordAuthorityCannotManageStaffOrGrantGoogleAccess() throws Exception {
        String page = "/admin/staff/google";
        var stale = user("quan-tri").roles("ADMIN");
        for (var account : List.of(
                new StaffDirectory.Account("quan-tri", "Văn phòng", "ADMIN", false),
                new StaffDirectory.Account("quan-tri", "Văn phòng", "TEACHER", true))) {
            when(staff.find("quan-tri")).thenReturn(Optional.of(account));
            mvc.perform(get(page).with(stale)).andExpect(status().isForbidden());
            mvc.perform(post(page + "/1/approve").with(stale).with(csrf()).param("username", "co-mai"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(page + "/1/revoke").with(stale).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(post("/admin/staff").with(stale).with(csrf())).andExpect(status().isForbidden());
        }
        when(staff.find("quan-tri")).thenReturn(Optional.empty());
        mvc.perform(get(page).with(stale)).andExpect(status().isForbidden());
        when(staff.find("quan-tri")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("offline"));
        mvc.perform(get(page).with(stale)).andExpect(status().isForbidden());
        verifyNoInteractions(store);
    }

    @Test void missingCallbackStateCannotStartASession() throws Exception {
        mvc.perform(get("/login/oauth2/code/google").param("error","access_denied").param("state","stale"))
            .andExpect(redirectedUrl("/login/google-access"));
        verifyNoInteractions(store);
    }

    @Test void aCallbackErrorCannotClaimThatAnAccessRequestWasFiled() throws Exception {
        var result = mvc.perform(get("/login/oauth2/code/google").param("error","pending").param("state","invalid"))
                .andExpect(redirectedUrl("/login/google-access")).andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get("/login/google-access").session(session).param("email","do-not-render@example.com"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chưa thể đăng nhập")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("do-not-render"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Đang chờ duyệt"))));
        mvc.perform(get("/admin/staff").session(session)).andExpect(status().is3xxRedirection());
        verifyNoInteractions(store);
    }

    @Test void directLinksOrQueryParametersCannotCreateAnAccessNotice() throws Exception {
        mvc.perform(get("/login/google-access").param("google", "pending"))
                .andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login").param("google","pending"))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("chưa được duyệt"))));
        verifyNoInteractions(store);
    }

    @Test void verifiedPendingAccountGetsOnlyTheNoticeAndCanReturnToPasswordLogin() throws Exception {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        String email = "tutor@gmail.com";
        when(store.request("subject-3", email)).thenReturn(Optional.empty());
        var error = org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.security.oauth2.core.OAuth2AuthenticationException.class,
                () -> login.identify(GoogleApprovalTest.token("subject-3", email, true)));
        login.handleFailure(request, response, error);
        org.assertj.core.api.Assertions.assertThat(response.getRedirectedUrl()).isEqualTo("/login/google-access");
        var session = (org.springframework.mock.web.MockHttpSession) request.getSession(false);
        mvc.perform(get("/login/google-access").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đang chờ duyệt")))
                .andExpect(content().string(containsString("/oauth2/authorization/google")))
                .andExpect(content().string(containsString("Quay lại trang đăng nhập")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(email))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("subject-3"))));
        mvc.perform(get("/staff").session(session)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/guardians").session(session)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/staff/google").session(session)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/login").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"password\"")));
        mvc.perform(get("/login/google-access").session(session)).andExpect(redirectedUrl("/login"));
    }

    @Test void expiredNoticeDoesNotRender() throws Exception {
        var session = new org.springframework.mock.web.MockHttpSession();
        session.setAttribute(GoogleLogin.NOTICE, new GoogleLogin.Notice(true, java.time.Instant.EPOCH));
        mvc.perform(get("/login/google-access").session(session)).andExpect(redirectedUrl("/login"));
        org.assertj.core.api.Assertions.assertThat(session.getAttribute(GoogleLogin.NOTICE)).isNull();
    }

    @Test void activeGoogleSessionUsesLocalRoleThenStopsOnRevocation() throws Exception {
        var binding = new GoogleAccess.Binding(1,"co-mai","TEACHER");
        var who = new GoogleLogin.StaffIdentity(GoogleApprovalTest.token("g1","tutor@gmail.com",true),binding);
        var signedIn = authentication(new OAuth2AuthenticationToken(who,who.getAuthorities(),"google"));
        when(store.binding("g1","tutor@gmail.com")).thenReturn(Optional.of(binding),Optional.of(binding),Optional.empty());
        mvc.perform(get("/staff").with(signedIn)).andExpect(status().isOk());
        mvc.perform(get("/admin/staff/google").with(signedIn)).andExpect(status().isForbidden());
        mvc.perform(get("/staff").with(signedIn)).andExpect(redirectedUrl("/login/google-access"));
    }
}
