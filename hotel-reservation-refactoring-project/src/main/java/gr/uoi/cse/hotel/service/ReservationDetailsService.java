package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class ReservationDetailsService {

    private final ReservationRepository reservations;

    public ReservationDetailsService(ReservationRepository reservations) {
            this.reservations = reservations;
        }

    Reservation buildReservation(
            Guest guest,
            Room room,
            LocalDate checkIn,
            LocalDate checkOut,
            int adults,
            int children,
            boolean breakfast,
            boolean parking,
            boolean airportTransfer,
            String specialRequests,
            String source,
            BigDecimal deposit,
            PricingService.PricingResult price,
            LocalDateTime now) {

        Reservation r = new Reservation();

        r.setCode("RSV-"
            + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss"))
            + "-" + (reservations.count() + 1));

        r.setGuest(guest);

        applyReservationDetails(
        	    r, room, checkIn, checkOut,
        	    adults, children, breakfast, parking,
        	    airportTransfer, specialRequests, source, price
        	);

        r.setPaidAmount(BigDecimal.ZERO);
        r.setPaymentStatus(PaymentStatus.UNPAID);

        r.setStatus(
            deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0
                ? ReservationStatus.CONFIRMED
                : ReservationStatus.PENDING
        );

        r.setCreatedAt(now);
        r.setUpdatedAt(now);

        return r;
    }

    void applyReservationDetails(
            Reservation r,
            Room room,
            LocalDate checkIn,
            LocalDate checkOut,
            int adults,
            int children,
            boolean breakfast,
            boolean parking,
            boolean airportTransfer,
            String specialRequests,
            String source,
            PricingService.PricingResult price) {

        r.setRoom(room);
        r.setCheckInDate(checkIn);
        r.setCheckOutDate(checkOut);
        r.setAdults(adults);
        r.setChildren(children);
        r.setBreakfast(breakfast);
        r.setParking(parking);
        r.setAirportTransfer(airportTransfer);
        r.setSpecialRequests(TextSanitizer.clean(specialRequests));
        r.setSource(source);

        r.setRoomAmount(
            price.getRoomAmount().setScale(2, RoundingMode.HALF_UP)
        );
        r.setExtrasAmount(price.getExtrasAmount());
        r.setDiscountAmount(
            price.getDiscountAmount().setScale(2, RoundingMode.HALF_UP)
        );
        r.setTotalAmount(price.getTotalAmount());
    }

}
