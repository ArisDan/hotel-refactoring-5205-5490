package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.dto.CreateReservationRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.service.HotelManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ReservationController {

    private final HotelManager manager;

    public ReservationController(HotelManager manager) {
        this.manager = manager;
    }

    @GetMapping("/reservations")
    public String reservations(
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "ALL") String status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "ALL") String source,
            @RequestParam(defaultValue = "false") boolean unpaidOnly,
            Model m) {

        m.addAttribute("reservations",
                manager.searchReservations(query, status, from, to, source, unpaidOnly));
        m.addAttribute("statuses", ReservationStatus.values());
        return "reservations";
    }

    @GetMapping("/reservations/new")
    public String newReservation(Model m) {
        addReservationChoices(m);
        return "reservation-form";
    }

    @PostMapping("/reservations")
    public String create(
            @ModelAttribute CreateReservationRequest request,
            BindingResult bindingResult,
            @RequestParam Map<String, String> parameters,
            @RequestParam(defaultValue = "reception") String actor,
            RedirectAttributes f) throws MissingServletRequestParameterException {

        requireParameter(parameters, "guestId", "Long");
        requireParameter(parameters, "roomId", "Long");
        requireParameter(parameters, "checkIn", "LocalDate");
        requireParameter(parameters, "checkOut", "LocalDate");
        requireParameter(parameters, "adults", "int");
        requireParameter(parameters, "source", "String");

        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid reservation parameters");
        }

        try {
            Reservation r = manager.createReservation(request, actor);
            f.addFlashAttribute("message", "Reservation " + r.getCode() + " created");
            return "redirect:/reservations/" + r.getId();
        } catch (RuntimeException e) {
            f.addFlashAttribute("error", e.getMessage());
            return "redirect:/reservations/new";
        }
    }

    @GetMapping("/reservations/{id}")
    public String reservation(@PathVariable Long id, Model m) {
        m.addAttribute("reservation", manager.getReservation(id));
        m.addAttribute("payments", manager.payments(id));
        return "reservation-detail";
    }

    @GetMapping("/reservations/{id}/edit")
    public String edit(@PathVariable Long id, Model m) {
        m.addAttribute("reservation", manager.getReservation(id));
        addReservationChoices(m);
        return "reservation-form";
    }

    @PostMapping("/reservations/{id}")
    public String update(
            @PathVariable Long id,
            @ModelAttribute UpdateReservationRequest request,
            BindingResult bindingResult,
            @RequestParam Map<String, String> parameters,
            @RequestParam(defaultValue = "reception") String actor,
            RedirectAttributes f) throws MissingServletRequestParameterException {

        requireParameter(parameters, "roomId", "Long");
        requireParameter(parameters, "checkIn", "LocalDate");
        requireParameter(parameters, "checkOut", "LocalDate");
        requireParameter(parameters, "adults", "int");
        requireParameter(parameters, "source", "String");

        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid reservation parameters");
        }

        try {
            manager.updateReservation(id, request, actor);
            f.addFlashAttribute("message", "Reservation updated");
            return "redirect:/reservations/" + id;
        } catch (RuntimeException e) {
            f.addFlashAttribute("error", e.getMessage());
            return "redirect:/reservations/" + id + "/edit";
        }
    }

    @PostMapping("/reservations/{id}/cancel")
    public String cancel(
            @PathVariable Long id,
            @ModelAttribute CancellationRequest request,
            BindingResult bindingResult,
            @RequestParam Map<String, String> parameters,
            @RequestParam(defaultValue = "reception") String actor,
            RedirectAttributes f) throws MissingServletRequestParameterException {

        requireParameter(parameters, "reason", "String");
        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid cancellation parameters");
        }
        return ControllerActionExecutor.executeAction(
                () -> manager.cancelReservation(id, request, actor),
                "Reservation cancelled", "/reservations/" + id, f);
    }

    @PostMapping("/reservations/{id}/check-in")
    public String checkIn(
            @PathVariable Long id,
            @ModelAttribute CheckInRequest request,
            BindingResult bindingResult,
            @RequestParam Map<String, String> parameters,
            @RequestParam(defaultValue = "reception") String actor,
            RedirectAttributes f) throws MissingServletRequestParameterException {

        requireParameter(parameters, "actualAdults", "int");
        requireParameter(parameters, "documentNumber", "String");
        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid check-in parameters");
        }
        return ControllerActionExecutor.executeAction(
                () -> manager.checkIn(id, request, actor),
                "Guest checked in", "/reservations/" + id, f);
    }

    @PostMapping("/reservations/{id}/check-out")
    public String checkOut(
            @PathVariable Long id,
            @ModelAttribute CheckOutRequest request,
            BindingResult bindingResult,
            @RequestParam Map<String, String> parameters,
            @RequestParam(defaultValue = "reception") String actor,
            RedirectAttributes f) throws MissingServletRequestParameterException {

        requireParameter(parameters, "paymentReference", "String");
        if (bindingResult.hasErrors()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid check-out parameters");
        }
        return ControllerActionExecutor.executeAction(
                () -> manager.checkOut(id, request, actor),
                "Guest checked out", "/reservations/" + id, f);
    }

    @PostMapping("/reservations/{id}/payments")
    public String payment(
            @PathVariable Long id,
            @RequestParam BigDecimal amount,
            @RequestParam String method,
            @RequestParam String reference,
            @RequestParam(defaultValue = "reception") String actor,
            @RequestParam(defaultValue = "true") boolean sendReceipt,
            RedirectAttributes f) {

        return ControllerActionExecutor.executeAction(
                () -> manager.recordPayment(id, amount, method, reference, actor, sendReceipt),
                "Payment recorded", "/reservations/" + id, f);
    }

    private void requireParameter(
            Map<String, String> parameters,
            String name,
            String type) throws MissingServletRequestParameterException {
        if (!parameters.containsKey(name)) {
            throw new MissingServletRequestParameterException(name, type);
        }
    }

    private void addReservationChoices(Model m) {
        m.addAttribute("rooms", manager.activeRooms());
        m.addAttribute("guests", manager.allGuests());
    }
}