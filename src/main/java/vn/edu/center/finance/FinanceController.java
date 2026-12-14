package vn.edu.center.finance;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.TypeMismatchException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.UUID;

@Controller
@RequestMapping("/admin/finance")
class FinanceController {
    private static final String REDIRECT = "redirect:/admin/finance";
    private final FinanceService finance;
    private final FinanceReport report;
    private final FinanceAccess access;

    FinanceController(FinanceService finance, FinanceReport report, ObjectProvider<FinanceAccess> access) {
        this.finance = finance;
        this.report = report;
        this.access = access.getIfAvailable(() -> request ->
                request.getUserPrincipal() != null && request.isUserInRole("ADMIN"));
    }

    @ModelAttribute
    void checkAdmin(HttpServletRequest request) {
        if (!access.isAdmin(request)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @GetMapping
    String index(@RequestParam(defaultValue = "") String month, Model model) {
        YearMonth period = month.isEmpty() ? null : YearMonth.parse(month);
        if (period != null && (period.getYear() < 1 || period.getYear() > 9999)) {
            throw new FinanceException("Tháng không hợp lệ.");
        }
        var dashboard = report.dashboard(period);
        model.addAttribute("today", LocalDate.now(FinanceService.LOCAL_ZONE));
        model.addAttribute("month", month);
        model.addAttribute("requestId", UUID.randomUUID());
        model.addAttribute("plans", dashboard.plans());
        model.addAttribute("charges", dashboard.charges());
        model.addAttribute("receipts", dashboard.receipts());
        model.addAttribute("rates", dashboard.rates());
        model.addAttribute("wages", dashboard.wages());
        model.addAttribute("expenses", dashboard.expenses());
        model.addAttribute("stats", dashboard.stats());
        return "finance/index";
    }

    @PostMapping("/plans")
    String setPlan(@RequestParam long enrollmentId, @RequestParam String mode,
                   @RequestParam String amount, RedirectAttributes flash) {
        finance.setPlan(enrollmentId, mode, vnd(amount));
        return success(flash, "Đã lưu mức học phí.");
    }

    @PostMapping("/charges")
    String charge(@RequestParam long enrollmentId, @RequestParam LocalDate date, @RequestParam String mode,
                  @RequestParam String amount, RedirectAttributes flash) {
        finance.charge(enrollmentId, date, mode, vnd(amount));
        return success(flash, "Đã lập khoản học phí.");
    }

    @PostMapping("/receipts")
    String receive(@RequestParam long chargeId, @RequestParam String amount, @RequestParam LocalDate date,
                   @RequestParam UUID requestId, RedirectAttributes flash) {
        finance.receive(chargeId, vnd(amount), date, requestId);
        return success(flash, "Đã lưu phiếu thu.");
    }

    @PostMapping("/rates")
    String setTeacherRate(@RequestParam String teacher, @RequestParam String amount, RedirectAttributes flash) {
        finance.setTeacherRate(teacher, vnd(amount));
        return success(flash, "Đã lưu đơn giá cho giáo viên.");
    }

    @PostMapping("/wages/{lessonId}/pay")
    String payWage(@PathVariable long lessonId, @RequestParam LocalDate date, RedirectAttributes flash) {
        finance.payWage(lessonId, date);
        return success(flash, "Đã ghi nhận trả thù lao.");
    }

    @PostMapping("/expenses")
    String addExpense(@RequestParam String description, @RequestParam String amount, @RequestParam LocalDate date,
                      @RequestParam UUID requestId, RedirectAttributes flash) {
        finance.addExpense(description, vnd(amount), date, requestId);
        return success(flash, "Đã ghi khoản chi.");
    }

    @PostMapping("/expenses/{id}/pay")
    String payExpense(@PathVariable long id, @RequestParam LocalDate date, RedirectAttributes flash) {
        finance.payExpense(id, date);
        return success(flash, "Đã ghi nhận thanh toán khoản chi.");
    }

    private static long vnd(String input) {
        if (!input.matches("[0-9]{1,15}")) {
            throw new FinanceException("Nhập số tiền nguyên bằng đồng, tối đa 15 chữ số.");
        }
        return Long.parseLong(input);
    }

    private static String success(RedirectAttributes flash, String message) {
        flash.addFlashAttribute("notice", message);
        return REDIRECT;
    }

    @ExceptionHandler(FinanceException.class)
    String invalid(FinanceException error, RedirectAttributes flash) {
        flash.addFlashAttribute("error", error.getMessage());
        return REDIRECT;
    }

    @ExceptionHandler({TypeMismatchException.class, MissingServletRequestParameterException.class,
            DateTimeParseException.class})
    String malformed(RedirectAttributes flash) {
        flash.addFlashAttribute("error", "Thiếu thông tin hoặc sai định dạng. Vui lòng kiểm tra lại.");
        return REDIRECT;
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    String conflict(RedirectAttributes flash) {
        flash.addFlashAttribute("error", "Khoản này đã được ghi hoặc dữ liệu đã thay đổi. Vui lòng kiểm tra lại.");
        return REDIRECT;
    }
}
