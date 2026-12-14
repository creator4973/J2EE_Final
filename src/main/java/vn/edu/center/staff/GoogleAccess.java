package vn.edu.center.staff;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

class GoogleAccess {
    private final JdbcClient db;
    GoogleAccess(JdbcClient db) { this.db = db; }

    record Binding(long id, String username, String role) {}
    record Entry(long id, String email, String username, String displayName, String role) {}

    // Always key by the Google subject. A matching email can never grant an account.
    Optional<Binding> request(String subject, String email) {
        db.sql("""
            INSERT INTO google_staff_access (google_sub,email) VALUES (:s,:e)
            ON DUPLICATE KEY UPDATE google_sub = google_sub
            """).param("s", subject).param("e", email).update();
        return binding(subject, email);
    }

    Optional<Binding> binding(String subject, String email) {
        return db.sql("""
            SELECT g.id,a.username,a.role FROM google_staff_access g
            JOIN staff_accounts a ON a.username=g.username
            WHERE g.google_sub=:s AND g.email=:e AND a.enabled AND a.username NOT LIKE 'demo-%'
            """).param("s", subject).param("e", email)
            .query((rs,n) -> new Binding(rs.getLong(1),rs.getString(2),rs.getString(3))).optional();
    }

    List<Entry> all() {
        return db.sql("""
            SELECT g.id,g.email,g.username,a.display_name,a.role FROM google_staff_access g
            LEFT JOIN staff_accounts a ON a.username=g.username
            ORDER BY g.username IS NULL DESC,g.id DESC
            """).query((rs,n) -> new Entry(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5))).list();
    }

    boolean approve(long id, String username) {
        return db.sql("""
            UPDATE google_staff_access g JOIN staff_accounts a ON a.username=:u
            SET g.username=a.username WHERE g.id=:id AND g.username IS NULL
            AND a.enabled AND a.username NOT LIKE 'demo-%'
            """).param("id", id).param("u", username).update() == 1;
    }

    boolean revoke(long id) {
        return db.sql("DELETE FROM google_staff_access WHERE id=:id").param("id",id).update() == 1;
    }
}
