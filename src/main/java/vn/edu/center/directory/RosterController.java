package vn.edu.center.directory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.center.domain.*;

@Controller
class RosterController {
    private final StudentRepository students;
    private final StudyClassRepository classes;
    private final EnrollmentRepository enrollments;
    private final RosterService roster;

    RosterController(StudentRepository students, StudyClassRepository classes,
                     EnrollmentRepository enrollments, RosterService roster) {
        this.students=students; this.classes=classes; this.enrollments=enrollments; this.roster=roster;
    }

    record StudentForm(Long id, @NotBlank @Size(max=16) String code, @NotBlank @Size(max=80) String fullName) {}
    record ClassForm(Long id, @NotBlank @Size(max=16) String code, @NotBlank @Size(max=80) String name,
                     @NotNull @Min(1) @Max(12) Integer grade, boolean oneToOne) {}
    record EnrollmentForm(@NotNull @Positive Long studentId, @NotNull @Positive Long classId,
                          @NotNull LocalDate startDate, LocalDate endDate) {}

    @GetMapping("/students")
    String students(@RequestParam(required=false) Long edit,Model model) {
        if (!model.containsAttribute("studentForm")) model.addAttribute("studentForm",
            (edit==null ? java.util.Optional.<Student>empty() : students.findById(edit))
                .map(s->new StudentForm(s.getId(),s.getCode(),s.getFullName())).orElse(new StudentForm(null,"","")));
        model.addAttribute("rows",students.findAll(Sort.by("fullName","id")));
        return "directory/students";
    }

    @PostMapping("/students")
    String student(@Valid @ModelAttribute StudentForm form, BindingResult errors, Model model) {
        if (!errors.hasErrors()) try {
            Student student=form.id()==null ? new Student(form.code(),form.fullName())
                : students.findById(form.id()).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy học viên."));
            student.update(form.code(),form.fullName());
            students.saveAndFlush(student);
            return "redirect:/students";
        } catch (DataIntegrityViolationException e) { errors.rejectValue("code","duplicate","Mã học viên đã tồn tại."); }
          catch (IllegalArgumentException e) { errors.reject("student.invalid",e.getMessage()); }
        return students(null,model);
    }

    @GetMapping("/classes")
    String classes(@RequestParam(required=false) Long edit,Model model) {
        if (!model.containsAttribute("classForm")) model.addAttribute("classForm",
            (edit==null ? java.util.Optional.<StudyClass>empty() : classes.findById(edit))
                .map(c->new ClassForm(c.getId(),c.getCode(),c.getName(),c.getGrade(),c.isOneToOne()))
                .orElse(new ClassForm(null,"","",null,false)));
        model.addAttribute("rows",classes.findAll(Sort.by("name","id")));
        return "directory/classes";
    }

    @PostMapping("/classes")
    String studyClass(@Valid @ModelAttribute ClassForm form, BindingResult errors, Model model) {
        if (!errors.hasErrors()) try {
            roster.saveClass(form.id(),form.code(),form.name(),form.grade(),form.oneToOne());
            return "redirect:/classes";
        } catch (DataIntegrityViolationException e) { errors.rejectValue("code","duplicate","Mã lớp đã tồn tại."); }
          catch (IllegalArgumentException e) { errors.reject("class.invalid",e.getMessage()); }
        return classes(null,model);
    }

    @GetMapping("/enrollments")
    String enrollments(Model model) {
        if (!model.containsAttribute("enrollmentForm")) model.addAttribute("enrollmentForm",
            new EnrollmentForm(null,null,LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")),null));
        model.addAttribute("students",students.findAll(Sort.by("fullName","id")));
        model.addAttribute("classes",classes.findAll(Sort.by("name","id")));
        model.addAttribute("rows",enrollments.findAll(Sort.by("startDate","id").descending()));
        return "directory/enrollments";
    }

    @PostMapping("/enrollments")
    String enroll(@Valid @ModelAttribute EnrollmentForm form,BindingResult errors,Model model) {
        if (!errors.hasErrors()) try {
            roster.enroll(form.studentId(),form.classId(),form.startDate(),form.endDate());
            return "redirect:/enrollments";
        } catch (DataIntegrityViolationException e) { errors.reject("enrollment.duplicate","Học viên đã có hồ sơ ghi danh trong lớp này."); }
          catch (IllegalArgumentException e) { errors.reject("enrollment.invalid",e.getMessage()); }
        return enrollments(model);
    }

    @PostMapping("/enrollments/{id}/end")
    String end(@PathVariable long id,@RequestParam LocalDate endDate,RedirectAttributes feedback) {
        try { roster.end(id,endDate); feedback.addFlashAttribute("success","Đã lưu ngày kết thúc."); }
        catch (IllegalArgumentException e) { feedback.addFlashAttribute("error",e.getMessage()); }
        return "redirect:/enrollments";
    }
}
