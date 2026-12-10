package gr.uoi.cse.hotel.web;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

final class ControllerActionExecutor {

    private ControllerActionExecutor() {
    }

    static String executeAction(
            Runnable action,
            String successMessage,
            String redirectPath,
            RedirectAttributes f) {

        try {
            action.run();
            f.addFlashAttribute("message", successMessage);

        } catch (RuntimeException e) {
            f.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:" + redirectPath;
    }
}