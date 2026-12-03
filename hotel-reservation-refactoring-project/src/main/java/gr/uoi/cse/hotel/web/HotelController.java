package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.service.HotelManager;
import gr.uoi.cse.hotel.dto.CreateReservationRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.dto.GuestData;
import gr.uoi.cse.hotel.dto.PricingRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.validation.BindingResult;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import gr.uoi.cse.hotel.dto.CancellationRequest;

@Controller
public class HotelController {

	private final HotelManager manager;

	public HotelController(HotelManager m) {
		manager = m;

	}

	@GetMapping("/")
	public String dashboard(Model m) {
		m.addAttribute("reservations", manager.allReservations());
		m.addAttribute("rooms", manager.allRooms());
		m.addAttribute("guests", manager.allGuests());
		return "dashboard";

	}

	@GetMapping("/reservations")
	public String reservations(@RequestParam(required = false) String query,
			@RequestParam(defaultValue = "ALL") String status,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "ALL") String source, @RequestParam(defaultValue = "false") boolean unpaidOnly,
			Model m) {
		m.addAttribute("reservations", manager.searchReservations(query, status, from, to, source, unpaidOnly));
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
	        @RequestParam Map<String, String> parameters,
	        @RequestParam(defaultValue = "reception") String actor,
	        RedirectAttributes f)
	        throws MissingServletRequestParameterException {

	    requireParameter(parameters, "guestId", "Long");
	    requireParameter(parameters, "roomId", "Long");
	    requireParameter(parameters, "checkIn", "LocalDate");
	    requireParameter(parameters, "checkOut", "LocalDate");
	    requireParameter(parameters, "adults", "int");
	    requireParameter(parameters, "source", "String");

	    try {
	        Reservation r = manager.createReservation(request, actor);

	        f.addFlashAttribute(
	            "message",
	            "Reservation " + r.getCode() + " created"
	        );

	        return "redirect:/reservations/" + r.getId();

	    } catch (RuntimeException e) {
	        f.addFlashAttribute("error", e.getMessage());
	        return "redirect:/reservations/new";
	    }
	}
	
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
	        RedirectAttributes f)
	        throws MissingServletRequestParameterException {

	    requireParameter(parameters, "roomId", "Long");
	    requireParameter(parameters, "checkIn", "LocalDate");
	    requireParameter(parameters, "checkOut", "LocalDate");
	    requireParameter(parameters, "adults", "int");
	    requireParameter(parameters, "source", "String");

	    if (bindingResult.hasErrors()) {
	        throw new ResponseStatusException(
	            HttpStatus.BAD_REQUEST,
	            "Invalid reservation parameters"
	        );
	    }

	    try {
	        manager.updateReservation(id, request, actor);

	        f.addFlashAttribute(
	            "message",
	            "Reservation updated"
	        );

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
	        RedirectAttributes f)
	        throws MissingServletRequestParameterException {

	    requireParameter(parameters, "reason", "String");

	    if (bindingResult.hasErrors()) {
	        throw new ResponseStatusException(
	            HttpStatus.BAD_REQUEST,
	            "Invalid cancellation parameters"
	        );
	    }

	    try {
	        manager.cancelReservation(id, request, actor);

	        f.addFlashAttribute(
	            "message",
	            "Reservation cancelled"
	        );

	    } catch (RuntimeException e) {
	        f.addFlashAttribute("error", e.getMessage());
	    }

	    return "redirect:/reservations/" + id;
	}

	@PostMapping("/reservations/{id}/check-in")
	public String checkIn(@PathVariable Long id, @RequestParam int actualAdults,
			@RequestParam(defaultValue = "0") int actualChildren, @RequestParam String documentNumber,
			@RequestParam(defaultValue = "false") boolean roomInspected, @RequestParam(required = false) String notes,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean sendWelcome, RedirectAttributes f) {
		try {
			manager.checkIn(id, actualAdults, actualChildren, documentNumber, roomInspected, notes, actor, sendWelcome);
			f.addFlashAttribute("message", "Guest checked in");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/reservations/" + id;

	}

	@PostMapping("/reservations/{id}/check-out")
	public String checkOut(@PathVariable Long id, @RequestParam(defaultValue = "0") BigDecimal minibar,
			@RequestParam(defaultValue = "0") BigDecimal damages, @RequestParam(defaultValue = "0") BigDecimal lateFee,
			@RequestParam(defaultValue = "CARD") String paymentMethod, @RequestParam String paymentReference,
			@RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean emailInvoice, RedirectAttributes f) {
		try {
			manager.checkOut(id, minibar, damages, lateFee, paymentMethod, paymentReference, actor, emailInvoice);
			f.addFlashAttribute("message", "Guest checked out");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/reservations/" + id;

	}

	@PostMapping("/reservations/{id}/payments")
	public String payment(@PathVariable Long id, @RequestParam BigDecimal amount, @RequestParam String method,
			@RequestParam String reference, @RequestParam(defaultValue = "reception") String actor,
			@RequestParam(defaultValue = "true") boolean sendReceipt, RedirectAttributes f) {
		try {
			manager.recordPayment(id, amount, method, reference, actor, sendReceipt);
			f.addFlashAttribute("message", "Payment recorded");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/reservations/" + id;

	}

	@GetMapping("/quote")
	public String quote(
	        @ModelAttribute PricingRequest request,
	        BindingResult bindingResult,
	        Model m) {

	    // Check parameter binding errors
	    if (bindingResult.hasErrors()) {
	        throw new ResponseStatusException(
	            HttpStatus.BAD_REQUEST,
	            "Invalid quote parameters"
	        );
	    }

	    // Display available rooms
	    m.addAttribute("rooms", manager.activeRooms());

	    // Calculate quotation only if room is selected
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

	@GetMapping("/guests")
	public String guests(Model m) {
		m.addAttribute("guests", manager.allGuests());
		return "guests";

	}

	@GetMapping("/guests/new")
	public String newGuest() {
		return "guest-form";

	}

	@GetMapping("/guests/{id}/edit")
	public String editGuest(@PathVariable Long id, Model m) {
		m.addAttribute("guest", manager.getGuest(id));
		return "guest-form";

	}

	@PostMapping("/guests")
	public String createGuest(
	        @ModelAttribute GuestData data,
	        BindingResult bindingResult,
	        @RequestParam Map<String, String> parameters,
	        @RequestParam(defaultValue = "reception") String actor,
	        @RequestParam(defaultValue = "true") boolean sendWelcome,
	        RedirectAttributes f)
	        throws MissingServletRequestParameterException {

	    // Preserve required request parameters
	    requireParameter(parameters, "firstName", "String");
	    requireParameter(parameters, "lastName", "String");
	    requireParameter(parameters, "email", "String");
	    requireParameter(parameters, "country", "String");

	    // Check binding errors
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

	    // Preserve required request parameters
	    requireParameter(parameters, "firstName", "String");
	    requireParameter(parameters, "lastName", "String");
	    requireParameter(parameters, "email", "String");
	    requireParameter(parameters, "country", "String");

	    // Check binding errors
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

	@PostMapping("/rooms/{id}/clean")
	public String clean(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean inspected,
			@RequestParam(defaultValue = "housekeeping") String employee, RedirectAttributes f) {
		try {
			manager.markRoomClean(id, inspected, employee);
			f.addFlashAttribute("message", "Room marked clean");

		} catch (RuntimeException e) {
			f.addFlashAttribute("error", e.getMessage());

		}
		return "redirect:/";

	}

	@GetMapping("/reports")
	public String reports() {
		return "reports";

	}

	@GetMapping("/reports/export")
	public ResponseEntity<String> report(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "false") boolean includeCancelled,
			@RequestParam(defaultValue = "true") boolean details, @RequestParam(defaultValue = "TEXT") String format) {
		String data = manager.managementReport(from, to, includeCancelled, details, format);

		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						"attachment;filename=hotel-report." + ("CSV".equalsIgnoreCase(format) ? "csv" : "txt"))
				.contentType(MediaType.TEXT_PLAIN).body(data);

	}

	@GetMapping("/events")
	public String events(Model m) {
		m.addAttribute("events", manager.events());
		return "events";

	}

	@GetMapping("/outbox")
	public String outbox(Model m) {
		m.addAttribute("messages", manager.outbox());
		return "outbox";

	}

	@PostMapping("/outbox/clear")
	public String clear() {
		manager.clearOutbox();
		return "redirect:/outbox";

	}

	private void addReservationChoices(Model m) {
		m.addAttribute("rooms", manager.activeRooms());
		m.addAttribute("guests", manager.allGuests());

	}

}
