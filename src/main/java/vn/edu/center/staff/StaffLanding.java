package vn.edu.center.staff;
import java.time.Instant;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class StaffLanding {
    @GetMapping("/login")
    String login(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.removeAttribute(GoogleLogin.NOTICE);
        return "staff/login";
    }

    @GetMapping(GoogleLogin.ACCESS_PAGE)
    String googleAccess(HttpServletRequest request, Authentication auth, Model model) {
        if (auth != null) return "redirect:/staff";
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(GoogleLogin.NOTICE) instanceof GoogleLogin.Notice notice)
                || !Instant.now().isBefore(notice.expiresAt())) {
            if (session != null) session.removeAttribute(GoogleLogin.NOTICE);
            return "redirect:/login";
        }
        model.addAttribute("pending", notice.pending());
        return "staff/google-access";
    }

    @GetMapping("/staff")
    String landing(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))
            ? "redirect:/" : "staff/home";
    }
}
