package vn.edu.center;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.center.domain.StudyClass;
import vn.edu.center.domain.StudyClassRepository;
import vn.edu.center.staff.StaffAssignments;
import vn.edu.center.staff.StaffDirectory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlTestSchema
@SpringBootTest(properties = {"center.seed=true", "center.mam-test=true"})
@AutoConfigureMockMvc
class MamScheduleTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired StudyClassRepository classes;
    @Autowired StaffAssignments assignments;
    @Autowired StaffDirectory staff;

    @Test
    void cancellationPreservesTheDatedRowAndOnlyLeavesActiveLessonsOnTheLandingPage() throws Exception {
        var admin = StaffTestLogin.as(mvc, "demo-admin");
        var group = classes.save(new StudyClass("MAM-02", "Lớp Mầm lịch sử"));
        assignments.assign(group.getId(), "demo-teacher", "LEAD");
        var today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        mvc.perform(post("/teaching/generate").session(admin).with(csrf())
                        .param("classId", group.getId().toString()).param("teacher", "demo-teacher")
                        .param("firstDate", today.toString()).param("startTime", "08:00").param("weeks", "2"))
                .andExpect(redirectedUrl("/teaching"));
        var ids = db.queryForList("select id from teaching_lessons where class_id=? order by lesson_date",
                Long.class, group.getId());
        assertThat(ids).hasSize(2);
        long cancelled = ids.getLast();
        mvc.perform(post("/teaching/{id}/cancel", cancelled).session(admin).with(csrf()))
                .andExpect(redirectedUrl("/teaching"));
        mvc.perform(get("/").session(admin)).andExpect(status().isOk())
                .andExpect(model().attribute("todayCount", 1))
                .andExpect(content().string(not(containsString("href=\"/teaching/" + cancelled + "\""))));
        mvc.perform(get("/teaching").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Lịch sử và buổi đã hủy")))
                .andExpect(content().string(containsString("href=\"/teaching/" + cancelled + "\"")))
                .andExpect(content().string(containsString("Đã hủy")));
        assertThat(db.queryForList("select status from teaching_lessons where class_id=? order by lesson_date",
                String.class, group.getId())).containsExactly("SCHEDULED", "CANCELLED");
    }

    @Test
    void adminMustChooseASubstituteForOneDatedLessonOnly() throws Exception {
        var admin = StaffTestLogin.as(mvc, "demo-admin");
        var lead = StaffTestLogin.as(mvc, "demo-teacher");
        var group = classes.save(new StudyClass("MAM-01", "Lớp Mầm thử nghiệm"));
        assignments.assign(group.getId(), "demo-teacher", "LEAD");
        staff.create("mam-cover", "Giáo viên dự phòng", UUID.randomUUID().toString(), "TEACHER");
        staff.create("mam-disabled", "Giáo viên đã nghỉ", UUID.randomUUID().toString(), "TEACHER");
        db.update("update staff_accounts set enabled=false where username='mam-disabled'");
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);
        mvc.perform(post("/teaching/generate").session(admin).with(csrf())
                        .param("classId", group.getId().toString()).param("teacher", "demo-teacher")
                        .param("firstDate", date.toString()).param("startTime", "17:00").param("weeks", "2"))
                .andExpect(redirectedUrl("/teaching"));
        var ids = db.queryForList("select id from teaching_lessons where class_id=? order by lesson_date",
                Long.class, group.getId());
        assertThat(ids).hasSize(2);
        long first = ids.getFirst(), next = ids.getLast();
        mvc.perform(post("/teaching/{id}/cover", first).session(lead).with(csrf())
                        .param("reason", "Cần hỗ trợ buổi đầu"))
                .andExpect(status().is3xxRedirection());

        for (String asset : new String[] {"/teaching/mam/cover.js", "/teaching/mam/schedule.css", "/admin/mam-overview.css"}) {
            mvc.perform(get(asset).session(admin)).andExpect(status().isOk());
        }
        mvc.perform(get("/teaching").session(lead)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("mam-cover"))))
                .andExpect(content().string(not(containsString("<dialog"))));
        mvc.perform(get("/teaching").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Hôm nay và sắp tới")))
                .andExpect(content().string(containsString("data-group=\"" + group.getId() + "\"")))
                .andExpect(content().string(containsString("/admin/teaching/" + first + "/cover")));
        mvc.perform(get("/").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Hôm nay")))
                .andExpect(content().string(containsString("Việc cần xử lý")))
                .andExpect(content().string(containsString("Buổi học sắp tới")))
                .andExpect(content().string(containsString("Cần hỗ trợ buổi đầu")))
                .andExpect(content().string(containsString("/teaching/" + next)));
        String action = "/admin/teaching/" + first + "/cover";
        String inbox = mvc.perform(get("/admin/teaching").session(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(inbox).contains("<dialog", action, "value=\"SUBSTITUTE\"", "value=\"mam-cover\"")
                .doesNotContain("value=\"demo-teacher\"", "value=\"mam-disabled\"", "value=\"demo-admin\"")
                .containsPattern("<select(?=[^>]*name=\"username\")[^>]*\\brequired\\b[^>]*>\\s*"
                        + "<option(?=[^>]*value=\"\")(?=[^>]*disabled)[^>]*selected")
                .doesNotContainPattern("<option(?=[^>]*value=\"[^\"]+\")[^>]*\\bselected\\b");
        mvc.perform(post(action).session(admin).param("role", "SUBSTITUTE").param("username", "mam-cover"))
                .andExpect(status().isForbidden());
        mvc.perform(post(action).session(lead).with(csrf()).param("role", "SUBSTITUTE").param("username", "mam-cover"))
                .andExpect(status().isForbidden());
        for (String ineligible : new String[] {"demo-teacher", "mam-disabled", "demo-assistant"}) {
            mvc.perform(post(action).session(admin).with(csrf()).param("role", "SUBSTITUTE").param("username", ineligible))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(action).session(admin).with(csrf()).param("role", "SUBSTITUTE").param("username", ""))
                .andExpect(status().isBadRequest());
        assertThat(db.queryForObject("select cover_role from teaching_lessons where id=?", String.class, first)).isNull();
        mvc.perform(post(action).session(admin).with(csrf()).param("role", "SUBSTITUTE").param("username", "mam-cover"))
                .andExpect(redirectedUrl("/admin/teaching"))
                .andExpect(flash().attribute("handledLesson", first));
        mvc.perform(post(action).session(admin).with(csrf()).param("role", "SUBSTITUTE").param("username", "mam-cover"))
                .andExpect(status().isConflict());

        assertThat(db.queryForList("""
                select concat(teacher, '/', coalesce(cover_role, '-'), '/', coalesce(cover_username, '-'))
                from teaching_lessons where class_id=? order by lesson_date
                """, String.class, group.getId()))
                .containsExactly("demo-teacher/SUBSTITUTE/mam-cover", "demo-teacher/-/-");
        mvc.perform(get("/teaching/{id}", first).with(user("mam-cover").roles("TEACHER")))
                .andExpect(status().isOk());
        mvc.perform(get("/teaching/{id}", next).with(user("mam-cover").roles("TEACHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/teaching").session(admin))
                .andExpect(content().string(not(containsString(action))));
    }
}
