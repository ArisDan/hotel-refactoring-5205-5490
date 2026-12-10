package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class StayService {

    private final ReservationQueryService queries;
    private final ReservationRepository reservations;
    private final GuestRepository guests;
    private final RoomRepository rooms;
    private final PaymentService paymentService;
    private final NotificationService notifications;
    private final AuditService audit;

    public StayService(ReservationQueryService queries, ReservationRepository reservations,
             GuestRepository guests, RoomRepository rooms, PaymentService paymentService,
             NotificationService notifications, AuditService audit) {
            this.queries = queries;
            this.reservations = reservations;
            this.guests = guests;
            this.rooms = rooms;
            this.paymentService = paymentService;
            this.notifications = notifications;
            this.audit = audit;
        }

    public Reservation checkIn(
            Long id,
            CheckInRequest request,
            String actor) {

        int actualAdults = request.getActualAdults();
        int actualChildren = request.getActualChildren();
        String documentNumber = request.getDocumentNumber();
        boolean roomInspected = request.isRoomInspected();
        String notes = request.getNotes();
        boolean sendWelcome = request.isSendWelcome();

        Reservation r = queries.getReservation(id);

        if (r.getStatus() != ReservationStatus.CONFIRMED)
            throw new IllegalStateException(
                "Only confirmed reservations can check in"
            );

        if (!LocalDate.now().equals(r.getCheckInDate()))
            throw new IllegalStateException(
                "Check-in is allowed only on arrival date"
            );

        if (actualAdults < 1 ||
                actualAdults + actualChildren > r.getRoom().getCapacity())
            throw new IllegalArgumentException(
                "Invalid guest count"
            );

        if (documentNumber == null ||
                documentNumber.trim().length() < 5)
            throw new IllegalArgumentException(
                "Identity document is required"
            );

        if (!roomInspected || !r.getRoom().isClean())
            throw new IllegalStateException(
                "Room must be inspected and clean"
            );

        r.setAdults(actualAdults);
        r.setChildren(actualChildren);

        r.getGuest().setDocumentNumber(documentNumber.trim());

        r.setStatus(ReservationStatus.CHECKED_IN);
        r.setActualCheckIn(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());

        r.getRoom().setClean(false);

        reservations.save(r);
        guests.save(r.getGuest());
        rooms.save(r.getRoom());

        audit.record(new HotelEvent(
            "RESERVATION",
            id,
            "CHECKED_IN",
            actor,
            "guests=" + (actualAdults + actualChildren)
                + ", notes=" + TextSanitizer.clean(notes),
            LocalDateTime.now()
        ));

        if (sendWelcome) {
            notifications.queueRaw(
                "TO=" + r.getGuest().getEmail()
                + "|SUBJECT=Welcome"
                + "|BODY=Welcome to our hotel. Room "
                + r.getRoom().getNumber()
            );
        }

        return r;
    }

    public Reservation checkOut(
            Long id,
            CheckOutRequest request,
            String actor) {

        BigDecimal minibar = request.getMinibar();
        BigDecimal damages = request.getDamages();
        BigDecimal lateFee = request.getLateFee();
        String paymentMethod = request.getPaymentMethod();
        String paymentReference = request.getPaymentReference();
        boolean emailInvoice = request.isEmailInvoice();

        Reservation r = queries.getReservation(id);

        if (r.getStatus() != ReservationStatus.CHECKED_IN)
            throw new IllegalStateException(
                "Only checked-in reservations can check out"
            );

        if (minibar == null || minibar.signum() < 0
                || damages == null || damages.signum() < 0
                || lateFee == null || lateFee.signum() < 0)
            throw new IllegalArgumentException(
                "Charges cannot be negative"
            );

        BigDecimal charges = minibar.add(damages).add(lateFee);

        r.setTotalAmount(
            r.getTotalAmount().add(charges)
        );

        BigDecimal balance = r.getTotalAmount()
            .subtract(r.getPaidAmount());

        if (balance.signum() > 0) {
            paymentService.recordPaymentInternal(
                r,
                balance,
                paymentMethod,
                paymentReference,
                actor
            );
        }

        r.setStatus(ReservationStatus.CHECKED_OUT);
        r.setActualCheckOut(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());

        r.getRoom().setClean(false);

        r.getGuest().setStays(
            r.getGuest().getStays() + 1
        );

        r.getGuest().setLoyaltyPoints(
            r.getGuest().getLoyaltyPoints()
            + r.getTotalAmount().intValue() / 10
        );

        reservations.save(r);
        rooms.save(r.getRoom());
        guests.save(r.getGuest());

        audit.record(new HotelEvent(
            "RESERVATION",
            id,
            "CHECKED_OUT",
            actor,
            "extra charges=" + charges
                + ", total=" + r.getTotalAmount(),
            LocalDateTime.now()
        ));

        if (emailInvoice) {
            notifications.queueRaw(
                "TO=" + r.getGuest().getEmail()
                + "|SUBJECT=Invoice " + r.getCode()
                + "|BODY=Total EUR " + r.getTotalAmount()
                + ", paid EUR " + r.getPaidAmount()
            );
        }

        return r;
    }

}
