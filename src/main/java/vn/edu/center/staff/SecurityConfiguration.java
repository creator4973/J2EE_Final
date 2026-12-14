package vn.edu.center.staff;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfiguration {
    @Bean
    GoogleAccess googleAccess(JdbcClient db) { return new GoogleAccess(db); }

    @Bean
    GoogleLogin centerGoogle(@Value("${GOOGLE_CLIENT_ID:}") String id,
                             @Value("${GOOGLE_CLIENT_SECRET:}") String secret, GoogleAccess access) {
        return new GoogleLogin(id,secret,access);
    }

    @Bean
    SecurityFilterChain staffSecurity(HttpSecurity http, GoogleLogin google, StaffDirectory staff) throws Exception {
        google.configure(http);
        if (!google.enabled()) {
            http.authorizeHttpRequests(a -> a.requestMatchers("/admin/staff/google", "/admin/staff/google/**").denyAll());
        } else {
            http.authorizeHttpRequests(a -> a.requestMatchers("/admin/staff", "/admin/staff/**")
                .access((auth, ctx) -> new AuthorizationDecision(currentAdmin(auth.get(), staff))));
        }
        return http.authorizeHttpRequests(a -> a
                .requestMatchers("/login", GoogleLogin.ACCESS_PAGE, "/center.css", "/favicon.ico", "/error").permitAll()
                .requestMatchers("/", "/admin", "/admin/**", "/students/**", "/classes/**",
                        "/enrollments/**", "/attendance/**", "/homework/**").hasRole("ADMIN")
                .requestMatchers("/staff", "/teaching/**", "/notice/**").hasAnyRole("ADMIN", "TEACHER", "ASSISTANT")
                .anyRequest().denyAll())
            .formLogin(f -> f.loginPage("/login").defaultSuccessUrl("/staff").permitAll())
            .logout(l -> l.logoutSuccessUrl("/login?logout"))
            .build();
    }

    // A password session can outlive a change of role or account status.
    private boolean currentAdmin(Authentication auth, StaffDirectory staff) {
        if (!auth.isAuthenticated() || auth.getName() == null || auth.getName().startsWith("demo-")
                || auth.getAuthorities().stream().noneMatch(r -> "ROLE_ADMIN".equals(r.getAuthority()))) {
            return false;
        }
        try {
            return staff.find(auth.getName()).filter(a -> a.enabled() && "ADMIN".equals(a.role())
                    && a.username().equals(auth.getName()) && !a.username().startsWith("demo-")).isPresent();
        } catch (DataAccessException unavailable) {
            return false;
        }
    }

    @Bean PasswordEncoder staffPasswordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    UserDetailsService staffUsers(JdbcClient jdbc) {
        return rawUsername -> jdbc.sql("SELECT username, password_hash, role, enabled FROM staff_accounts WHERE username = :username")
            .param("username", rawUsername.strip().toLowerCase(Locale.ROOT))
            .query((rs, row) -> User.withUsername(rs.getString("username"))
                .password(rs.getString("password_hash")).roles(rs.getString("role"))
                .disabled(!rs.getBoolean("enabled")).build())
            .optional().orElseThrow(() -> new UsernameNotFoundException("Unknown staff account"));
    }

    @Bean
    ApplicationRunner staffBootstrap(StaffDirectory staff,
            @Value("${center.seed:true}") boolean demo, @Value("${center.admin.password:}") String adminPassword) {
        return args -> {
            if (!adminPassword.isBlank()) staff.createIfMissing("admin", "Quản trị viên", adminPassword, "ADMIN");
            if (demo) {
                staff.createIfMissing("demo-admin", "Quản trị mẫu", "Demo-Center-146!", "ADMIN");
                staff.createIfMissing("demo-teacher", "Cô Mai", "Demo-Center-146!", "TEACHER");
                staff.createIfMissing("demo-assistant", "Trợ giảng Linh", "Demo-Center-146!", "ASSISTANT");
            }
        };
    }
}
