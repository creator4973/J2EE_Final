package vn.edu.center.directory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.center.domain.StudentRepository;

@Controller
@RequestMapping("/admin/guardians")
class DirectoryController {
    private final GuardianDirectory directory;
    private final StudentRepository students;
    DirectoryController(GuardianDirectory directory, StudentRepository students) {
        this.directory=directory; this.students=students;
    }

    record ContactForm(Long id, @NotBlank @Size(max=90) String fullName,
        @NotBlank @Pattern(regexp="^\\+?[0-9][0-9 .()-]{6,22}$") String phone,
        @Email @Size(max=130) String email, @Size(max=250) String address) {}
    record LinkForm(@NotNull @Positive Long studentId, @NotNull @Positive Long guardianId,
        @NotBlank @Size(max=40) String relationship, boolean primaryContact) {}

    @GetMapping
    String index(@RequestParam(required=false) Long edit, Model model) {
        ContactForm form = directory.guardians().stream().filter(g -> edit != null && g.id()==edit)
            .findFirst().map(g -> new ContactForm(g.id(),g.fullName(),g.phone(),g.email(),g.address()))
            .orElse(new ContactForm(null,"","","",""));
        if (!model.containsAttribute("contactForm")) model.addAttribute("contactForm",form);
        if (!model.containsAttribute("linkForm")) model.addAttribute("linkForm",new LinkForm(null,null,"",false));
        model.addAttribute("guardians",directory.guardians());
        model.addAttribute("links",directory.links());
        model.addAttribute("students",students.findAll(Sort.by("fullName","id")));
        return "directory/guardians";
    }

    @PostMapping
    String save(@Valid @ModelAttribute ContactForm form, BindingResult errors, Model model, RedirectAttributes message) {
        if (!errors.hasErrors()) {
            try {
                directory.save(form.id(),form.fullName(),form.phone(),form.email()==null ? "" : form.email(),form.address()==null ? "" : form.address());
                message.addFlashAttribute("success","Đã lưu hồ sơ phụ huynh.");
                return "redirect:/admin/guardians";
            } catch (IllegalArgumentException e) { errors.reject("guardian.invalid",e.getMessage()); }
        }
        return index(null,model);
    }

    @PostMapping("/link")
    String link(@Valid @ModelAttribute LinkForm form, BindingResult errors, Model model, RedirectAttributes message) {
        if (!errors.hasErrors()) {
            try {
                directory.link(form.studentId(),form.guardianId(),form.relationship(),form.primaryContact());
                message.addFlashAttribute("success","Đã liên kết phụ huynh với học viên.");
                return "redirect:/admin/guardians";
            } catch (DataIntegrityViolationException | IllegalArgumentException e) {
                errors.reject("guardian.link.invalid","Không lưu được liên kết. Kiểm tra lại học viên và phụ huynh đã chọn.");
            }
        }
        return index(null,model);
    }
}
