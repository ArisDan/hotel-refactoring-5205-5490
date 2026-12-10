package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class ReservationService {

    private final RoomRepository rooms;
    private final GuestRepository guests;
    private final ReservationRepository reservations;
    private final ReservationQueryService queries;
    private final ReservationValidationService validation;
    private final ReservationDetailsService details;
    private final PricingService pricing;
    private final PaymentService paymentService;
    private final NotificationService notifications;
    private final AuditService audit;

    public ReservationService(RoomRepository rooms, GuestRepository guests,
             ReservationRepository reservations, ReservationQueryService queries,
             ReservationValidationService validation, ReservationDetailsService details,
             PricingService pricing, PaymentService paymentService,
             NotificationService notifications, AuditService audit) {
            this.rooms = rooms;
            this.guests = guests;
            this.reservations = reservations;
            this.queries = queries;
            this.validation = validation;
            this.details = details;
            this.pricing = pricing;
            this.paymentService = paymentService;
            this.notifications = notifications;
            this.audit = audit;
        }

    public Reservation createReservation(
            CreateReservationRequest request,
            String actor) {

        validation.validateReservationInput(
            request.getGuestId(),
            request.getRoomId(),
            request.getCheckIn(),
            request.getCheckOut(),
            request.getAdults(),
            request.getChildren(),
            request.getSpecialRequests(),
            request.getSource()
        );

        Guest guest = guests.findById(request.getGuestId())
            .orElseThrow(() ->
                new IllegalArgumentException("Guest not found"));

        Room room = rooms.findById(request.getRoomId())
            .orElseThrow(() ->
                new IllegalArgumentException("Room not found"));

        validation.validateRoomAvailability(
            room,
            request.getRoomId(),
            request.getCheckIn(),
            request.getCheckOut(),
            request.getAdults(),
            request.getChildren()
        );

        PricingService.PricingResult price = pricing.calculateReservationPrice(
            room,
            guest.isVip(),
            request.getCheckIn(),
            request.getCheckOut(),
            request.getAdults(),
            request.getChildren(),
            request.isBreakfast(),
            request.isParking(),
            request.isAirportTransfer(),
            request.getPromoCode()
        );

        LocalDateTime now = LocalDateTime.now();

        Reservation r = details.buildReservation(
            guest,
            room,
            request.getCheckIn(),
            request.getCheckOut(),
            request.getAdults(),
            request.getChildren(),
            request.isBreakfast(),
            request.isParking(),
            request.isAirportTransfer(),
            request.getSpecialRequests(),
            request.getSource(),
            request.getDeposit(),
            price,
            now
        );

        r = reservations.save(r);

        processDeposit(
            r,
            request.getDeposit(),
            request.getPaymentMethod(),
            actor
        );

        recordReservationCreation(r, actor, now);

        queueConfirmation(r, request.isSendConfirmation());

        return r;
    }

    private void processDeposit(
            Reservation reservation,
            BigDecimal deposit,
            String paymentMethod,
            String actor) {

        if (deposit != null &&
                deposit.compareTo(BigDecimal.ZERO) > 0) {

            paymentService.recordPaymentInternal(
                reservation,
                deposit,
                paymentMethod,
                "DEPOSIT-" + reservation.getCode(),
                actor
            );
        }
    }

    private void recordReservationCreation(
            Reservation reservation,
            String actor,
            LocalDateTime now) {

        audit.record(new HotelEvent(
            "RESERVATION",
            reservation.getId(),
            "CREATED",
            actor,
            "room=" + reservation.getRoom().getNumber()
                + ", total=" + reservation.getTotalAmount(),
            now
        ));
    }

    private void queueConfirmation(
            Reservation reservation,
            boolean sendConfirmation) {

        if (sendConfirmation) {
            notifications.queueRaw(
                "TO=" + reservation.getGuest().getEmail()
                + "|SUBJECT=Reservation " + reservation.getCode()
                + "|BODY=Stay " + reservation.getCheckInDate()
                + " to " + reservation.getCheckOutDate()
                + ", total EUR " + reservation.getTotalAmount()
            );
        }
    }

    public Reservation updateReservation(
            Long id,
            UpdateReservationRequest request,
            String actor) {

        Reservation r = queries.getReservation(id);

        validation.validateUpdateInput(
            request.getRoomId(),
            request.getCheckIn(),
            request.getCheckOut(),
            request.getAdults(),
            request.getChildren(),
            request.getSpecialRequests(),
            request.getSource()
        );

        if (r.getStatus() == ReservationStatus.CHECKED_OUT
                || r.getStatus() == ReservationStatus.CANCELLED)
            throw new IllegalStateException(
                "Completed or cancelled reservation cannot be edited");

        Room room = rooms.findById(request.getRoomId())
            .orElseThrow(() ->
                new IllegalArgumentException("Room not found"));

        if (!room.isActive())
            throw new IllegalStateException(
                "Inactive room cannot be reserved");

        if (request.getAdults() + request.getChildren()
    > room.getCapacity())
            throw new IllegalArgumentException(
                "Guest count exceeds room capacity");

        if (reservations.overlapping(
                request.getRoomId(),
                request.getCheckIn(),
                request.getCheckOut()
            ).stream().anyMatch(x -> !x.getId().equals(id)))
            throw new IllegalStateException(
                "Room is not available for these dates");

        PricingService.PricingResult price = pricing.calculateReservationPrice(
            room,
            r.getGuest().isVip(),
            request.getCheckIn(),
            request.getCheckOut(),
            request.getAdults(),
            request.getChildren(),
            request.isBreakfast(),
            request.isParking(),
            request.isAirportTransfer(),
            request.getPromoCode()
        );

        String changes =
            "room=" + r.getRoom().getNumber()
            + "->" + room.getNumber()
            + ", dates=" + r.getCheckInDate()
            + "/" + r.getCheckOutDate()
            + "->" + request.getCheckIn()
            + "/" + request.getCheckOut()
            + ", total=" + r.getTotalAmount()
            + "->" + price.getTotalAmount();

        details.applyReservationDetails(
            r,
            room,
            request.getCheckIn(),
            request.getCheckOut(),
            request.getAdults(),
            request.getChildren(),
            request.isBreakfast(),
            request.isParking(),
            request.isAirportTransfer(),
            request.getSpecialRequests(),
            request.getSource(),
            price
        );

        r.setUpdatedAt(LocalDateTime.now());
        reservations.save(r);

        audit.record(new HotelEvent(
            "RESERVATION",
            id,
            "UPDATED",
            actor,
            changes,
            LocalDateTime.now()
        ));

        if (request.isNotifyGuest())
            notifications.queueRaw(
                "TO=" + r.getGuest().getEmail()
                + "|SUBJECT=Reservation updated|BODY=" + changes
            );

        return r;
    }

}
