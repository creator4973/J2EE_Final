package vn.edu.center;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.beans.factory.annotation.Qualifier;

@ControllerAdvice(annotations = Controller.class)
class Navigation {
    private final RequestMappingHandlerMapping routes;

    Navigation(@Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping routes) {
        this.routes = routes;
    }

    @ModelAttribute("adminNavigation")
    boolean adminNavigation(jakarta.servlet.http.HttpServletRequest request) {
        return request.isUserInRole("ADMIN");
    }

    private boolean hasRoute(String path) {
        return routes.getHandlerMethods().keySet().stream()
                .anyMatch(mapping -> mapping.getPatternValues().contains(path));
    }

    @ModelAttribute("rosterReady")
    boolean rosterReady() {
        return hasRoute("/students") && hasRoute("/classes") && hasRoute("/enrollments");
    }

    @ModelAttribute("lessonsReady")
    boolean lessonsReady() {
        return hasRoute("/attendance") && hasRoute("/homework");
    }
}
