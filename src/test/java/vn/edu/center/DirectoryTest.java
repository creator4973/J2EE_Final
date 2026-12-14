package vn.edu.center;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties = "center.seed=true")
@AutoConfigureMockMvc
class DirectoryTest {
    @Autowired MockMvc mvc;
    @Test
    void adminCanOpenGuardianAndStaffDirectories() throws Exception {
        mvc.perform(get("/admin/guardians").session(StaffTestLogin.as(mvc,"demo-admin"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("<h1>Phụ huynh</h1>")));
        mvc.perform(get("/admin/staff").session(StaffTestLogin.as(mvc,"demo-admin"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("demo-teacher")));
    }
    @Test
    void teachersCannotOpenTheFullGuardianDirectory() throws Exception {
        mvc.perform(get("/admin/guardians").session(StaffTestLogin.as(mvc,"demo-teacher"))).andExpect(status().isForbidden());
    }
}
