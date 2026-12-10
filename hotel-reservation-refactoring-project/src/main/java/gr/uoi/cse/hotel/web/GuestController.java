package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.GuestData;
import gr.uoi.cse.hotel.service.HotelManager;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
public class GuestController {

    private final HotelManager manager;

    public GuestController(HotelManager manager) {
        this.manager = manager;
    }

    // Display all guests
    @GetMapping("/guests")
    public String guests(Model m) {
        m.addAttribute("guests", manager.allGuests());
        return "guests";
    }

    // Show new guest form
    @GetMapping("/guests/new")
    public String newGuest() {
        return "guest-form";
    }

    // Show edit guest form
    @GetMapping("/guests/{id}/edit")
    public String editGuest(@PathVariable Long id, Model m) {
        m.addAttribute("guest", manager.getGuest(id));
        return "guest-form";
    }

    // Create guest
    @PostMapping("/guests")
    public String createGuest(
            @ModelAttribute GuestData data,
            BindingResult bindingResult,
            @RequestParam Map<String, String> parameters,
            @RequestParam(defaultValue = "reception") String actor,
            @RequestParam(defaultValue = "true") boolean sendWelcome,
            RedirectAttributes f)
            throws MissingServletRequestParameterException {

        requireParameter(parameters, "firstName", "String");
        requireParameter(parameters, "lastName", "String");
        requireParameter(parameters, "email", "String");
        requireParameter(parameters, "country", "String");

        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid guest parameters"
            );
        }

        try {
            manager.createGuest(data, actor, sendWelcome);

            f.addFlashAttribute("message", "Guest created");
            return "redirect:/guests";

        } catch (RuntimeException e) {
            f.addFlashAttribute("error", e.getMessage());
            return "redirect:/guests/new";
        }
    }

    // Update guest
    @PostMapping("/guests/{id}")
    public String updateGuest(
            @PathVariable Long id,
            @ModelAttribute GuestData data,
            BindingResult bindingResult,
            @RequestParam Map<String, String> parameters,
            @RequestParam(defaultValue = "reception") String actor,
            @RequestParam(defaultValue = "true") boolean sendNotice,
            RedirectAttributes f)
            throws MissingServletRequestParameterException {

        requireParameter(parameters, "firstName", "String");
        requireParameter(parameters, "lastName", "String");
        requireParameter(parameters, "email", "String");
        requireParameter(parameters, "country", "String");

        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid guest parameters"
            );
        }

        try {
            manager.updateGuest(id, data, actor, sendNotice);

            f.addFlashAttribute("message", "Guest updated");
            return "redirect:/guests";

        } catch (RuntimeException e) {
            f.addFlashAttribute("error", e.getMessage());
            return "redirect:/guests/" + id + "/edit";
        }
    }

    // Preserve required request parameter validation
    private void requireParameter(
            Map<String, String> parameters,
            String name,
            String type)
            throws MissingServletRequestParameterException {

        if (!parameters.containsKey(name)) {
            throw new MissingServletRequestParameterException(
                name, type
            );
        }
    }
}