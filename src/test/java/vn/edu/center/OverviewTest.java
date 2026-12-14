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
class OverviewTest {
    @Autowired MockMvc mvc;

    @Test
    void rendersTheFictionalClassAndAssignment() throws Exception {
        mvc.perform(get("/").session(StaffTestLogin.as(mvc,"demo-admin")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nguyễn Minh An")))
                .andExpect(content().string(containsString("Tiếng Anh 7")))
                .andExpect(content().string(containsString("Viết 5 câu giới thiệu bản thân")));
    }
}
