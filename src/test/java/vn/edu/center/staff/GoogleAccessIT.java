package vn.edu.center.staff;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.center.MySqlTestSchema;
import static org.assertj.core.api.Assertions.*;

@MySqlTestSchema
@SpringBootTest(properties={"center.seed=false", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET="})
@Transactional
class GoogleAccessIT {
    @Autowired GoogleAccess access;
    @Autowired StaffDirectory staff;
    @Autowired JdbcTemplate db;

    @Test void pendingApproveDuplicateDisableRevokeAndReapplyOnInnoDb() {
        staff.create("co-mai","Cô Mai","mock-phrase-01","TEACHER");
        staff.create("demo-admin","Mẫu","mock-phrase-02","ADMIN");
        String email="teacher@example.com";
        assertThat(access.request("Subject-A",email)).isEmpty();
        assertThat(access.request("Subject-A",email)).isEmpty();
        assertThat(access.all()).hasSize(1);
        long id=access.all().getFirst().id();
        assertThat(access.approve(id,"missing")).isFalse();
        assertThat(access.approve(id,"demo-admin")).isFalse();
        assertThat(access.approve(id,"co-mai")).isTrue();
        assertThat(access.approve(id,"co-mai")).isFalse();
        assertThat(access.request("Subject-A",email)).contains(new GoogleAccess.Binding(id,"co-mai","TEACHER"));
        assertThat(access.binding("Subject-A","different@example.com")).isEmpty();
        assertThat(access.request("subject-a",email)).isEmpty();
        long other=access.all().getFirst().id();
        assertThatThrownBy(()->access.approve(other,"co-mai")).isInstanceOf(DuplicateKeyException.class);
        db.update("UPDATE staff_accounts SET enabled=false WHERE username='co-mai'");
        assertThat(access.binding("Subject-A",email)).isEmpty();
        assertThat(access.revoke(id)).isTrue();
        assertThat(access.revoke(id)).isFalse();
        assertThat(access.request("Subject-A",email)).isEmpty();
        assertThat(access.all().getFirst().id()).isNotEqualTo(id);
        assertThat(access.approve(other,"co-mai")).isFalse();
    }
}
