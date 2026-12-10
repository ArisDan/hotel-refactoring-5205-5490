package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class ReservationQueryService {

    private final ReservationRepository reservations;

    public ReservationQueryService(ReservationRepository reservations) {
            this.reservations = reservations;
        }

    public List<Reservation> searchReservations(String query, String status, LocalDate from, LocalDate to,
    		String source, boolean unpaidOnly) {

    	List<Reservation> result = new ArrayList<>(reservations.findAllByOrderByCheckInDateDesc());

    	if (query != null && !query.isBlank()) {
    		String q = query.trim().toLowerCase();
    		result = result.stream()
    				.filter(x -> x.getCode().toLowerCase().contains(q)
    						|| x.getGuest().getFullName().toLowerCase().contains(q)
    						|| x.getGuest().getEmail().toLowerCase().contains(q)
    						|| x.getRoom().getNumber().toLowerCase().contains(q))
    				.toList();

    	}

    	if (status != null && !status.isBlank() && !status.equals("ALL")) {
    		ReservationStatus s = ReservationStatus.valueOf(status);
    		result = result.stream().filter(x -> x.getStatus() == s).toList();

    	}

    	if (from != null)
    		result = result.stream().filter(x -> !x.getCheckOutDate().isBefore(from)).toList();

    	if (to != null)
    		result = result.stream().filter(x -> !x.getCheckInDate().isAfter(to)).toList();

    	if (source != null && !source.isBlank() && !source.equals("ALL"))
    		result = result.stream().filter(x -> source.equalsIgnoreCase(x.getSource())).toList();

    	if (unpaidOnly)
    		result = result.stream().filter(
    				x -> x.getPaymentStatus() != PaymentStatus.PAID && x.getStatus() != ReservationStatus.CANCELLED)
    				.toList();

    	return result;

    }

    public Reservation getReservation(Long id) {
    	return reservations.findById(id).orElseThrow(() -> new IllegalArgumentException("Reservation not found"));

    }

    public List<Reservation> allReservations() {
    	return reservations.findAllByOrderByCheckInDateDesc();

    }

}
