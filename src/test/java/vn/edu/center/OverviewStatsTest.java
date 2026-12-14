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
@SpringBootTest(properties={"center.seed=true","center.stats-test=true"})
@AutoConfigureMockMvc
class OverviewStatsTest {
    @Autowired MockMvc mvc;
    @Test void managerSeesDatedEnrollmentAndStaffStatistics() throws Exception {
        mvc.perform(get("/").session(StaffTestLogin.as(mvc,"demo-admin"))).andExpect(status().isOk())
            .andExpect(model().attribute("activeStudents",3L))
            .andExpect(model().attribute("teacherCount",1L))
            .andExpect(content().string(containsString("Lớp theo khối")));
    }
}
