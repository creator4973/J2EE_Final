package vn.edu.center.staff;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.center.domain.StudyClassRepository;

@Controller
@RequestMapping("/admin/staff")
class StaffAdminController {
    private final StaffDirectory staff;
    private final StaffAssignments assignments;
    private final StudyClassRepository classes;
    StaffAdminController(StaffDirectory staff, StaffAssignments assignments, StudyClassRepository classes) {
        this.staff=staff; this.assignments=assignments; this.classes=classes;
    }

    record StaffForm(@NotBlank @Pattern(regexp="[a-zA-Z0-9][a-zA-Z0-9._-]{2,39}") String username,
        @NotBlank @Size(max=90) String displayName, @NotBlank @Size(min=10,max=72) String password,
        @NotBlank @Pattern(regexp="ADMIN|TEACHER|ASSISTANT") String role) {}
    record AssignmentForm(@NotNull @Positive Long classId,
        @NotBlank @Size(max=40) String username, @NotBlank @Pattern(regexp="LEAD|ASSISTANT") String duty) {}

    @GetMapping
    String index(Model model) {
        if (!model.containsAttribute("staffForm")) model.addAttribute("staffForm",new StaffForm("","","","TEACHER"));
        if (!model.containsAttribute("assignmentForm")) model.addAttribute("assignmentForm",new AssignmentForm(null,"","LEAD"));
        model.addAttribute("accounts",staff.list());
        model.addAttribute("assignments",assignments.list());
        model.addAttribute("classes",classes.findAll(Sort.by("name","id")));
        return "staff/admin";
    }

    @PostMapping
    String create(@Valid @ModelAttribute StaffForm form, BindingResult errors, Model model, RedirectAttributes message) {
        if (!errors.hasErrors()) {
            try {
                staff.create(form.username(),form.displayName(),form.password(),form.role());
                message.addFlashAttribute("success","Đã tạo tài khoản."); return "redirect:/admin/staff";
            } catch (DuplicateKeyException e) { errors.rejectValue("username","staff.duplicate","Tên đăng nhập đã tồn tại."); }
            catch (IllegalArgumentException e) { errors.reject("staff.invalid",e.getMessage()); }
        }
        return index(model);
    }

    @PostMapping("/assign")
    String assign(@Valid @ModelAttribute AssignmentForm form, BindingResult errors, Model model, RedirectAttributes message) {
        if (!errors.hasErrors()) {
            try {
                assignments.assign(form.classId(),form.username(),form.duty());
                message.addFlashAttribute("success","Đã lưu phân công."); return "redirect:/admin/staff";
            } catch (IllegalArgumentException e) { errors.reject("staff.invalid",e.getMessage()); }
        }
        return index(model);
    }
}
