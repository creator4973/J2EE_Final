package vn.edu.center.teaching;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpServletResponse;

@Controller
class TeachingController {
    private final TeachingService service;

    TeachingController(TeachingService service) {
        this.service = service;
    }

    @GetMapping("/teaching")
    String schedule(Model model) {
        var schedule = service.schedule();
        model.addAttribute("schedule", schedule);
        var today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var lessons = schedule.lessons().stream().collect(Collectors.partitioningBy(
                lesson -> lesson.open() && !lesson.lessonDate().isBefore(today)));
        model.addAttribute("today", today);
        model.addAttribute("nextLessons", lessons.get(true));
        model.addAttribute("history", lessons.get(false).reversed());
        if (schedule.admin()) {
            model.addAttribute("coverCandidates", service.coverCandidates());
            model.addAttribute("teachers", service.schedulingTeachers());
        }
        return "teaching/schedule";
    }

    @PostMapping("/teaching/generate")
    String generate(@RequestParam long classId, @RequestParam LocalDate firstDate, @RequestParam LocalTime startTime,
                    @RequestParam int weeks, @RequestParam(required = false) String teacher, RedirectAttributes flash) {
        int count = service.generate(classId, firstDate, startTime, weeks, teacher);
        flash.addFlashAttribute("notice", "Đã tạo " + count + " buổi học mới.");
        return "redirect:/teaching";
    }

    @GetMapping("/teaching/{id}")
    String detail(@PathVariable long id, Model model) {
        model.addAttribute("page", service.detail(id));
        return "teaching/lesson";
    }

    @PostMapping("/teaching/{id}/cancel")
    String cancel(@PathVariable long id) {
        service.cancel(id);
        return "redirect:/teaching";
    }

    @PostMapping("/teaching/{id}/attendance/present")
    String markUnrecordedPresent(@PathVariable long id, RedirectAttributes flash) {
        int count = service.markUnrecordedPresent(id);
        flash.addFlashAttribute("attendanceNotice", "Đã ghi nhận có mặt cho " + count + " học viên.");
        return "redirect:/teaching/{id}#attendance";
    }

    @PostMapping("/teaching/{id}/attendance")
    String mark(@PathVariable long id, @RequestParam long enrollmentId, @RequestParam TeachingService.Mark mark) {
        service.mark(id, enrollmentId, mark);
        return "redirect:/teaching/{id}";
    }

    @PostMapping("/teaching/{id}/leave")
    String leave(@PathVariable long id, @RequestParam long enrollmentId,
                 @RequestParam(required=false) Long guardianId, @RequestParam String reason) {
        if (guardianId == null) service.requestLeave(id,enrollmentId,reason);
        else service.recordPhoneLeave(id,enrollmentId,guardianId,reason);
        return "redirect:/teaching/{id}";
    }

    @PostMapping("/teaching/{id}/decide-leave")
    String decideLeave(@PathVariable long id, @RequestParam long enrollmentId, @RequestParam boolean approved) {
        service.decideLeave(id, enrollmentId, approved);
        return "redirect:/teaching/{id}";
    }

    @PostMapping("/teaching/{id}/cover")
    String requestCover(@PathVariable long id, @RequestParam String reason) {
        service.requestCover(id, reason);
        return "redirect:/teaching/{id}";
    }

    @GetMapping("/admin/teaching")
    String inbox(Model model) {
        model.addAttribute("requests", service.inbox());
        model.addAttribute("coverCandidates", service.coverCandidates());
        return "teaching/inbox";
    }

    @PostMapping("/admin/teaching/{id}/cover")
    String assign(@PathVariable long id, @RequestParam(required = false) String username,
                  @RequestParam TeachingService.CoverRole role, RedirectAttributes flash) {
        service.assign(id, username, role);
        flash.addFlashAttribute("notice", switch (role) {
            case SUBSTITUTE -> "Đã phân công giáo viên dạy thay cho một buổi.";
            case ASSISTANT -> "Đã phân công trợ giảng cho một buổi.";
            case REJECTED -> "Đã từ chối yêu cầu hỗ trợ.";
        });
        flash.addFlashAttribute("handledLesson", id);
        return "redirect:/admin/teaching";
    }

    @PostMapping("/teaching/{id}/homework")
    String homework(@PathVariable long id, @RequestParam String title, @RequestParam LocalDate dueDate) {
        service.homework(id, title, dueDate);
        return "redirect:/teaching/{id}";
    }

    @PostMapping("/teaching/{id}/homework/{task}/done")
    String done(@PathVariable long id, @PathVariable long task, @RequestParam long enrollmentId) {
        service.done(id, task, enrollmentId);
        return "redirect:/teaching/{id}";
    }

    @PostMapping("/teaching/{id}/complete")
    String complete(@PathVariable long id) {
        service.complete(id);
        return "redirect:/teaching/{id}";
    }

    @ExceptionHandler(ResponseStatusException.class)
    String problem(ResponseStatusException ex, HttpServletResponse response, Model model) {
        int status = ex.getStatusCode().value();
        response.setStatus(status);
        model.addAttribute("problem", switch (status) {
            case 403 -> "Bạn không có quyền thực hiện thao tác này.";
            case 404 -> "Không tìm thấy buổi học hoặc lớp học.";
            case 409 -> "Trạng thái buổi học không phù hợp. Hãy kiểm tra các yêu cầu đang chờ.";
            case 503 -> "Chưa thể ghi nhận buổi học. Dữ liệu chưa thay đổi, vui lòng thử lại.";
            default -> "Vui lòng kiểm tra dữ liệu đã nhập.";
        });
        return "teaching/problem";
    }
}
