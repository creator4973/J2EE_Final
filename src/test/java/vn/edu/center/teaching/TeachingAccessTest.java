package vn.edu.center.teaching;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TeachingAccessTest {
    @Test
    void missingAccessAdapterDeniesAccessEvenBeforeTeachingSchemaIsInstalled() throws Exception {
        var service = new TeachingService(new JdbcTemplate(), Optional.empty(), Optional.empty());
        var mvc = MockMvcBuilders.standaloneSetup(new TeachingController(service)).build();
        mvc.perform(get("/teaching")).andExpect(status().isForbidden());
        mvc.perform(get("/admin/teaching")).andExpect(status().isForbidden());
        mvc.perform(post("/teaching/1/complete")).andExpect(status().isForbidden());
    }
}
