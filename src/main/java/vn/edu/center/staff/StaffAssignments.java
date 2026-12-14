package vn.edu.center.staff;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffAssignments {
    private final JdbcClient db;
    StaffAssignments(JdbcClient db) { this.db=db; }
    public record Assignment(long classId,String className,String username,String displayName,String duty) {}

    public boolean assigned(long classId,String username) {
        return db.sql("SELECT COUNT(*) FROM class_staff cs JOIN staff_accounts a ON a.username=cs.username WHERE cs.class_id=:c AND cs.username=:u AND a.enabled=TRUE")
            .param("c",classId).param("u",username).query(Long.class).single()>0;
    }

    public List<Assignment> list() {
        return db.sql("""
            SELECT c.id,c.name,a.username,a.display_name,cs.duty
            FROM class_staff cs JOIN study_classes c ON c.id=cs.class_id
            JOIN staff_accounts a ON a.username=cs.username ORDER BY c.name, a.display_name
            """).query((rs,row) -> new Assignment(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5))).list();
    }

    @Transactional
    public void assign(long classId,String username,String duty) {
        db.sql("SELECT id FROM study_classes WHERE id=:c FOR UPDATE").param("c",classId).query(Long.class)
            .optional().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lớp học."));
        String role=db.sql("SELECT role FROM staff_accounts WHERE username=:u AND enabled=TRUE")
            .param("u",username).query(String.class).optional().orElse("");
        if (!(duty.equals("LEAD") && role.equals("TEACHER"))
            && !(duty.equals("ASSISTANT") && (role.equals("TEACHER") || role.equals("ASSISTANT"))))
            throw new IllegalArgumentException("Tài khoản không phù hợp với vai trò này.");
        int count=db.sql("UPDATE class_staff SET duty=:d WHERE class_id=:c AND username=:u")
            .param("d",duty).param("c",classId).param("u",username).update();
        if (count==0) db.sql("INSERT INTO class_staff(class_id,username,duty) VALUES (:c,:u,:d)")
            .param("c",classId).param("u",username).param("d",duty).update();
    }
}
