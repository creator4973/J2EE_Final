package vn.edu.center.directory;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GuardianDirectory {
    private final JdbcClient db;
    GuardianDirectory(JdbcClient db) { this.db = db; }

    public record Guardian(long id, String fullName, String phone, String email, String address) {}
    public record Link(long guardianId, long studentId, String studentName, String relationship, boolean primaryContact) {}

    List<Guardian> guardians() {
        return db.sql("SELECT id, full_name, phone, email, address FROM guardians ORDER BY full_name, id")
            .query((rs, row) -> new Guardian(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5))).list();
    }

    List<Link> links() {
        return db.sql("""
            SELECT l.guardian_id, l.student_id, s.full_name, l.relationship, l.primary_contact
            FROM guardian_students l JOIN students s ON s.id = l.student_id
            ORDER BY s.full_name, l.primary_contact DESC, l.guardian_id
            """).query((rs,row) -> new Link(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getBoolean(5))).list();
    }

    public boolean linked(long studentId, long guardianId) {
        return db.sql("SELECT COUNT(*) FROM guardian_students WHERE student_id=:s AND guardian_id=:g")
            .param("s",studentId).param("g",guardianId).query(Long.class).single() != 0;
    }

    void save(Long id, String name, String phone, String email, String address) {
        var sql = id == null
            ? "INSERT INTO guardians(full_name, phone, email, address) VALUES (:n,:p,:e,:a)"
            : "UPDATE guardians SET full_name=:n, phone=:p, email=:e, address=:a WHERE id=:id";
        var stmt = db.sql(sql).param("n",name.strip()).param("p",phone.strip()).param("e",email.strip()).param("a",address.strip());
        if (id != null) stmt.param("id",id);
        if (stmt.update() != 1) throw new IllegalArgumentException("Không tìm thấy hồ sơ phụ huynh.");
    }

    @Transactional
    public void link(long studentId, long guardianId, String relationship, boolean primaryContact) {
        db.sql("SELECT id FROM students WHERE id=:s FOR UPDATE").param("s",studentId).query(Long.class)
            .optional().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy học viên."));
        if (primaryContact) db.sql("UPDATE guardian_students SET primary_contact=FALSE WHERE student_id=:s")
            .param("s",studentId).update();
        if (linked(studentId,guardianId)) {
            db.sql("UPDATE guardian_students SET relationship=:r, primary_contact=:p WHERE student_id=:s AND guardian_id=:g")
                .param("s",studentId).param("g",guardianId).param("r",relationship.strip()).param("p",primaryContact).update();
        } else {
            db.sql("INSERT INTO guardian_students(student_id, guardian_id, relationship, primary_contact) VALUES (:s,:g,:r,:p)")
                .param("s",studentId).param("g",guardianId).param("r",relationship.strip()).param("p",primaryContact).update();
        }
    }
}
