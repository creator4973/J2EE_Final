package vn.edu.center.directory;

import java.math.BigInteger;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import vn.edu.center.finance.FinanceReport.*;
import vn.edu.center.staff.StaffDirectory.Account;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FamilyViewsTest.Views.class)
@ContextConfiguration(classes = FamilyViewsTest.Views.class)
@AutoConfigureMockMvc(addFilters = false)
class FamilyViewsTest {
    @Autowired MockMvc mvc;
    @org.springframework.test.context.bean.override.mockito.MockitoBean(name = "centerGoogle")
    vn.edu.center.staff.GoogleLogin centerGoogle;

    @org.springframework.boot.test.context.TestComponent
    @Controller
    static class Views {
        record Child(Long id, String code, String fullName) {}
        record StaffForm(String username, String displayName, String password, String role) {}
        record Assignment(Long classId, String username, String duty) {}

        private final List<Child> children = List.of(new Child(1L, "HV01", "Nguyễn An"),
                new Child(2L, "HV02", "Nguyễn An"), new Child(3L,"MAM-PARENT-DEMO","Nguyễn Bảo An"));

        @GetMapping("/students")
        String students(Model model) {
            model.addAttribute("studentForm", new Child(null, "", ""));
            model.addAttribute("rows", children);
            return "directory/students";
        }

        @GetMapping("/admin/staff")
        String staff(Model model) {
            model.addAttribute("staffForm", new StaffForm("", "", null, "TEACHER"));
            model.addAttribute("assignmentForm", new Assignment(null, "", "LEAD"));
            model.addAttribute("accounts", List.of(new Account("demo", "Lê Minh", "TEACHER", true), new Account("teacher-demo","Trần Minh Anh","TEACHER",true)));
            model.addAttribute("assignments", List.of());
            model.addAttribute("classes", List.of());
            return "staff/admin";
        }

        @GetMapping("/admin/guardians")
        String guardians(Model model) {
            model.addAttribute("contactForm", new DirectoryController.ContactForm(null, "", "", "", ""));
            model.addAttribute("linkForm", new DirectoryController.LinkForm(null, null, "", false));
            model.addAttribute("guardians", List.of(new GuardianDirectory.Guardian(8, "Trần Lan", "", "", ""), new GuardianDirectory.Guardian(9,"Nguyễn Thị Mai","","phuhuynh.mam.demo@example.invalid","")));
            model.addAttribute("links", List.of(new GuardianDirectory.Link(8, 1, "Nguyễn An", "Mẹ", true),
                    new GuardianDirectory.Link(8, 2, "Nguyễn An", "Mẹ", true)));
            model.addAttribute("students", children);
            return "directory/guardians";
        }

        @GetMapping("/admin/finance")
        String finance(Model model) {
            var date = LocalDate.of(2026, 9, 1);
            var zero = BigInteger.ZERO;
            model.addAttribute("today", date);
            model.addAttribute("month", "");
            model.addAttribute("stats", new Stats(zero, zero, zero, zero, zero, zero, zero, zero, zero));
            model.addAttribute("plans", List.of(new Plan(1, "HV01", "Nguyễn An", "L1", "Toán", "MONTH", 500000L),
                    new Plan(2, "HV02", "Nguyễn An", "L2", "Văn", "MONTH", 900000L)));
            model.addAttribute("charges", List.of(
                    new Charge(111, 1, "HV01", "Nguyễn An", "L1", date, "MONTH", null, 500000, 200000, UUID.randomUUID()),
                    new Charge(222, 2, "HV02", "Nguyễn An", "L2", date, "MONTH", null, 900000, 900000, UUID.randomUUID())));
            model.addAttribute("receipts", List.of(new Receipt(301, 111, "HV01", "Nguyễn An", date, 200000),
                    new Receipt(302, 222, "HV02", "Nguyễn An", date, 900000)));
            for (String key : List.of("wages", "rates", "expenses")) model.addAttribute(key, List.of());
            model.addAttribute("requestId", UUID.randomUUID());
            return "finance/index";
        }
    }

    @Test void guardianLinksResolveEachChildByCodeEvenWithIdenticalNames() throws Exception {
        mvc.perform(get("/admin/guardians")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-portrait-kind=\"guardian\"")))
                .andExpect(content().string(containsString("student=HV01#receipts")))
                .andExpect(content().string(containsString("student=HV02#receipts")));
    }

    @Test void childFilterPreservesUnfilteredHistoryAndSeparatesSameNameStudents() throws Exception {
        mvc.perform(get("/admin/finance").param("student", "HV01")).andExpect(status().isOk())
                .andExpect(content().string(containsString("#301")))
                .andExpect(content().string(not(containsString("#302"))))
                .andExpect(content().string(containsString("300.000 ₫")))
                .andExpect(content().string(not(containsString("900.000 ₫"))));
        mvc.perform(get("/admin/finance")).andExpect(status().isOk())
                .andExpect(content().string(containsString("#301")))
                .andExpect(content().string(containsString("#302")));
    }

    @Test void portraitsArePairedWithNamesAndStableKeys() throws Exception {
        mvc.perform(get("/students")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-portrait-kind=\"student\"")))
                .andExpect(content().string(containsString("data-portrait-key=\"1\"")))
                .andExpect(content().string(containsString("HV01 · Nguyễn An")));
        mvc.perform(get("/admin/staff")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-portrait-kind=\"staff\"")))
                .andExpect(content().string(containsString("Lê Minh")));
    }

    @Test void illustrationsAppearOnlyOnTheThreeExampleRecords() throws Exception {
        for (String url : List.of("/students","/admin/staff","/admin/guardians")) {
            String page = mvc.perform(get(url)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("/admin/mam-directory.css")))
                    .andReturn().getResponse().getContentAsString();
            org.assertj.core.api.Assertions.assertThat(page).containsOnlyOnce("class=\"mam-portrait\"")
                    .containsOnlyOnce("viewBox=\"0 0 100 100\"").contains("data-portrait-kind=");
        }
    }
}
