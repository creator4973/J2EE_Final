package vn.edu.center.staff;

import java.util.Locale;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class StaffDirectory {
    private final JdbcClient db;
    private final PasswordEncoder passwords;
    StaffDirectory(JdbcClient db, PasswordEncoder passwords) { this.db = db; this.passwords = passwords; }

    public record Account(String username, String displayName, String role, boolean enabled) {}

    public List<Account> list() {
        return db.sql("SELECT username, display_name, role, enabled FROM staff_accounts ORDER BY username")
            .query((rs, row) -> new Account(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBoolean(4))).list();
    }

    void createIfMissing(String username, String displayName, String password, String role) {
        if (find(username).isEmpty()) create(username, displayName, password, role);
    }

    public java.util.Optional<Account> find(String username) {
        return db.sql("SELECT username, display_name, role, enabled FROM staff_accounts WHERE username = :username")
            .param("username", username)
            .query((rs, row) -> new Account(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBoolean(4))).optional();
    }

    public void create(String username, String displayName, String password, String role) {
        String normalized = username.strip().toLowerCase(Locale.ROOT);
        if (!normalized.matches("[a-z0-9][a-z0-9._-]{2,39}") || displayName.isBlank() || displayName.length() > 90
                || !List.of("ADMIN", "TEACHER", "ASSISTANT").contains(role)
                || password.length() < 10 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("Thông tin tài khoản không hợp lệ.");
        db.sql("INSERT INTO staff_accounts (username, display_name, password_hash, role, enabled) VALUES (:u, :n, :p, :r, TRUE)")
            .param("u", normalized).param("n", displayName.strip()).param("p", passwords.encode(password))
            .param("r", role).update();
    }
}
