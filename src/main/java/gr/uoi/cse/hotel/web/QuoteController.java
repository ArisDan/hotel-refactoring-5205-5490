package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.PricingRequest;
import gr.uoi.cse.hotel.service.HotelManager;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class QuoteController {

    private final HotelManager manager;

    public QuoteController(HotelManager manager) {
        this.manager = manager;
    }

    @GetMapping("/quote")
    public String quote(
            @ModelAttribute PricingRequest request,
            BindingResult bindingResult,
            Model m) {

        // Validate parameter binding
        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid quote parameters"
            );
        }

        // Load available rooms
        m.addAttribute("rooms", manager.activeRooms());

        // Calculate price if a room is selected
        if (request.getRoomId() != null) {
            try {
                BigDecimal total =
                    manager.quoteReservation(request);

                m.addAttribute("quote", total);

            } catch (RuntimeException e) {
                m.addAttribute("error", e.getMessage());
            }
        }

        return "quote";
    }
}