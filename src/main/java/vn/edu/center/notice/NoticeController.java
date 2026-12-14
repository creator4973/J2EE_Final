package vn.edu.center.notice;

import java.security.Principal;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/notice")
class NoticeController {
    private static final String SCOPE = "(study_class_id = :classId OR (study_class_id IS NULL AND :classId IS NULL))";
    private final JdbcClient db;
    private final Optional<NoticeAssignments> assignments;

    NoticeController(JdbcClient db, Optional<NoticeAssignments> assignments) {
        this.db = db;
        this.assignments = assignments;
    }

    @ModelAttribute
    void authorize(HttpServletRequest request, @RequestParam(required = false) Long classId, Model model) {
        Principal user = request.getUserPrincipal();
        if (assignments.isEmpty() || user == null || user.getName() == null || user.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        boolean admin = request.isUserInRole("ADMIN");
        if (!admin) {
            boolean allowed = request.isUserInRole("TEACHER") && (classId == null
                    ? request.getMethod().equals("GET")
                    : assignments.get().assigned(classId, user.getName()));
            if (!allowed) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (classId != null && db.sql("SELECT COUNT(*) FROM study_classes WHERE id = ?")
                .param(classId).query(Long.class).single() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("admin", admin);
        model.addAttribute("classId", classId);
    }

    record ClassLink(long id, String label) {}
    record Notice(long id, String body, LocalDateTime createdAt) {}

    @GetMapping
    String board(HttpServletRequest request, @RequestParam(required = false) Long classId, Model model) {
        boolean admin = request.isUserInRole("ADMIN");
        String username = request.getUserPrincipal().getName();
        List<Long> ids = db.sql("SELECT id FROM study_classes").query(Long.class).list().stream()
                .filter(id -> admin || assignments.get().assigned(id, username)).toList();
        if (!admin && ids.isEmpty()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        List<ClassLink> links = ids.isEmpty() ? List.of() : db.sql(
                "SELECT id, code, name FROM study_classes WHERE id IN (:ids) ORDER BY code")
                .param("ids", ids).query((rs, i) -> new ClassLink(rs.getLong(1),
                        rs.getString(2) + " · " + rs.getString(3))).list();
        model.addAttribute("classes", links);
        if (admin || classId != null) {
            model.addAttribute("notices", db.sql(
                    "SELECT id, body, created_at FROM notices WHERE " + SCOPE + " ORDER BY id DESC")
                    .param("classId", classId, Types.BIGINT)
                    .query((rs, i) -> new Notice(rs.getLong(1), rs.getString(2),
                            rs.getObject(3, LocalDateTime.class))).list());
        }
        return "notice/index";
    }

    @PostMapping({"", "/{id}/edit"})
    String save(@PathVariable(required = false) Long id, @RequestParam(required = false) Long classId,
                @RequestParam(defaultValue = "") String body, RedirectAttributes redirect) {
        body = body.strip();
        if (body.isEmpty() || body.length() > 1000) {
            redirect.addFlashAttribute("error", "Nội dung thông báo cần từ 1 đến 1.000 ký tự.");
        } else if (id == null) {
            db.sql("INSERT INTO notices (study_class_id, body) VALUES (:classId, :body)")
                    .param("classId", classId, Types.BIGINT).param("body", body).update();
            redirect.addFlashAttribute("notice", "Đã đăng thông báo.");
        } else {
            int changed = db.sql("UPDATE notices SET body = :body WHERE id = :id AND " + SCOPE)
                    .param("classId", classId, Types.BIGINT).param("id", id).param("body", body).update();
            if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            redirect.addFlashAttribute("notice", "Đã sửa thông báo.");
        }
        return boardRedirect(classId, redirect);
    }

    @PostMapping("/{id}/delete")
    String withdraw(@PathVariable long id, @RequestParam(required = false) Long classId,
                    RedirectAttributes redirect) {
        int changed = db.sql("DELETE FROM notices WHERE id = :id AND " + SCOPE)
                .param("classId", classId, Types.BIGINT).param("id", id).update();
        if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        redirect.addFlashAttribute("notice", "Đã gỡ thông báo.");
        return boardRedirect(classId, redirect);
    }

    private String boardRedirect(Long classId, RedirectAttributes redirect) {
        if (classId != null) redirect.addAttribute("classId", classId);
        return "redirect:/notice";
    }
}
