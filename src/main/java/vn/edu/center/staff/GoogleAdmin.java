package vn.edu.center.staff;

import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/staff/google")
class GoogleAdmin {
    private final GoogleAccess store;
    private final StaffDirectory staff;
    private static final String BACK="redirect:/admin/staff/google";

    GoogleAdmin(GoogleAccess store, StaffDirectory staff) {
        this.store=store; this.staff=staff;
    }

    @GetMapping
    String index(Model model) {
        var entries=store.all();
        Set<String> linked=entries.stream().map(GoogleAccess.Entry::username)
            .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        model.addAttribute("entries",entries);
        model.addAttribute("available",staff.list().stream().filter(a -> a.enabled()
            && !a.username().startsWith("demo-") && !linked.contains(a.username())).toList());
        return "staff/google";
    }

    @PostMapping("/{id}/approve")
    String approve(@PathVariable long id, @RequestParam String username, RedirectAttributes message) {
        try {
            if (store.approve(id,username)) {
                message.addFlashAttribute("success","Đã duyệt. Nhân viên có thể đăng nhập lại bằng Google.");
                return BACK;
            }
        } catch (DuplicateKeyException duplicate) {
            // Two simultaneous approvals cannot claim the same staff identity.
        }
        message.addFlashAttribute("error","Không thể liên kết. Vui lòng kiểm tra lại yêu cầu và tài khoản nhân viên.");
        return BACK;
    }

    @PostMapping("/{id}/revoke")
    String revoke(@PathVariable long id, RedirectAttributes message) {
        if (store.revoke(id)) message.addFlashAttribute("success","Tài khoản Google này không còn trong danh sách.");
        else message.addFlashAttribute("error","Yêu cầu này không còn trong danh sách.");
        return BACK;
    }
}
