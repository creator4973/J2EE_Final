package vn.edu.center.staff;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.dao.DataAccessException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

public final class GoogleLogin {
    static final String ACCESS_PAGE = "/login/google-access";
    static final String NOTICE = GoogleLogin.class.getName() + ".notice";
    record Notice(boolean pending, Instant expiresAt) implements java.io.Serializable {}

    // Only a successful write after verified OIDC claims can create a pending notice.
    private static final class ApprovalRequired extends OAuth2AuthenticationException {
        ApprovalRequired() { super("pending"); }
    }

    private final String clientId, secret;
    private final GoogleAccess store;

    GoogleLogin(String clientId, String secret, GoogleAccess store) {
        this.clientId = clientId; this.secret = secret; this.store = store;
    }

    public boolean enabled() { return !clientId.isBlank() && !secret.isBlank(); }

    void configure(HttpSecurity http) throws Exception {
        if (!enabled()) return;
        var google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId(clientId).clientSecret(secret).scope("openid", "email", "profile")
            .redirectUri("https://j2ee-production-976c945b.up.railway.app/login/oauth2/code/google")
            .build();
        var registrations = new InMemoryClientRegistrationRepository(google);
        var requests = new DefaultOAuth2AuthorizationRequestResolver(registrations,
                DefaultOAuth2AuthorizationRequestResolver.DEFAULT_AUTHORIZATION_REQUEST_BASE_URI);
        requests.setAuthorizationRequestCustomizer(builder ->
                builder.additionalParameters(parameters -> parameters.put("prompt", "select_account")));
        http.oauth2Login(o -> o.loginPage("/login")
            .clientRegistrationRepository(registrations)
            .authorizationEndpoint(a -> a.authorizationRequestResolver(requests))
            .authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
            .userInfoEndpoint(info -> info.oidcUserService(request -> identify(request.getIdToken())))
            .defaultSuccessUrl("/staff", true)
            .failureHandler(this::handleFailure));
        // Re-check approval on each request, not just on the next sign-in.
        http.addFilterBefore(new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws ServletException, IOException {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth instanceof OAuth2AuthenticationToken token &&
                        (!(token.getPrincipal() instanceof StaffIdentity staff) || !stillApproved(staff))) {
                    showNotice(req, res, false);
                    return;
                }
                chain.doFilter(req,res);
            }
        }, AuthorizationFilter.class);
    }

    void handleFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException error)
            throws IOException {
        // An unsolicited invalid callback must not end an existing staff session.
        var old = request.getSession(false);
        if (!(error instanceof ApprovalRequired) && old != null && old.getAttribute(
                org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY)
                instanceof org.springframework.security.core.context.SecurityContext context
                && context.getAuthentication() != null && context.getAuthentication().isAuthenticated()) {
            response.sendRedirect(request.getContextPath() + "/staff");
            return;
        }
        showNotice(request, response, error instanceof ApprovalRequired);
    }

    private void showNotice(HttpServletRequest request, HttpServletResponse response, boolean pending)
            throws IOException {
        new SecurityContextLogoutHandler().logout(request, response,
                SecurityContextHolder.getContext().getAuthentication());
        request.getSession(true).setAttribute(NOTICE, new Notice(pending, Instant.now().plusSeconds(300)));
        response.sendRedirect(request.getContextPath() + ACCESS_PAGE);
    }

    // Spring's OIDC provider has already validated the signature, issuer, audience, expiry and nonce.
    StaffIdentity identify(OidcIdToken token) {
        String subject = token.getSubject();
        String email = token.getEmail();
        if (subject == null || !subject.matches("[!-~]{1,255}") || !Boolean.TRUE.equals(token.getEmailVerified())
                || email == null || email.length() > 254 || !email.matches("[^@\\s]+@[^@\\s]+"))
            throw new OAuth2AuthenticationException("invalid_identity");
        email = email.toLowerCase(Locale.ROOT);
        String domain = email.substring(email.indexOf('@') + 1);
        if (!"gmail.com".equals(domain) && !domain.equalsIgnoreCase(token.getClaimAsString("hd")))
            throw new OAuth2AuthenticationException("invalid_identity");
        try {
            var binding = store.request(subject, email).orElseThrow(ApprovalRequired::new);
            return new StaffIdentity(token, binding);
        } catch (DataAccessException ex) {
            throw new OAuth2AuthenticationException("lookup_failed");
        }
    }

    boolean stillApproved(StaffIdentity staff) {
        try {
            return store.binding(staff.getSubject(), staff.getEmail().toLowerCase(Locale.ROOT))
                .filter(staff.binding::equals).isPresent();
        } catch (DataAccessException ex) {
            return false;
        }
    }

    static final class StaffIdentity extends DefaultOidcUser {
        private final GoogleAccess.Binding binding;
        StaffIdentity(OidcIdToken token, GoogleAccess.Binding binding) {
            super(List.of(new SimpleGrantedAuthority("ROLE_" + binding.role())), token);
            this.binding = binding;
        }
        @Override public String getName() { return binding.username(); }
    }
}
