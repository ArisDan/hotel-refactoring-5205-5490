package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class CancellationService {

    private final ReservationQueryService queries;
    private final ReservationRepository reservations;
    private final PaymentService paymentService;
    private final NotificationService notifications;
    private final AuditService audit;

    public CancellationService(ReservationQueryService queries,
             ReservationRepository reservations, PaymentService paymentService,
             NotificationService notifications, AuditService audit) {
            this.queries = queries;
            this.reservations = reservations;
            this.paymentService = paymentService;
            this.notifications = notifications;
            this.audit = audit;
        }

    public Reservation cancelReservation(
            Long id,
            CancellationRequest request,
            String actor) {

        Reservation r = queries.getReservation(id);

        validateCancellation(
            r,
            request.getReason()
        );

        BigDecimal fee = calculateCancellationFee(
            r,
            request.isWaiveFee()
        );

        BigDecimal refundAmount = paymentService.processCancellationRefund(
            r,
            fee,
            request.isRefund()
        );

        r.setStatus(ReservationStatus.CANCELLED);
        r.setUpdatedAt(LocalDateTime.now());

        reservations.save(r);

        recordCancellationEvent(
            id,
            request.getReason(),
            fee,
            refundAmount,
            actor
        );

        queueCancellationNotification(
            r,
            fee,
            refundAmount,
            request.isNotifyGuest()
        );

        return r;
    }

    private void validateCancellation(
            Reservation reservation,
            String reason) {

        if (reservation.getStatus() == ReservationStatus.CHECKED_IN ||
                 reservation.getStatus() == ReservationStatus.CHECKED_OUT)
            throw new IllegalStateException(
                "Checked-in or completed stay cannot be cancelled");

        if (reservation.getStatus() == ReservationStatus.CANCELLED)
            throw new IllegalStateException(
                "Reservation is already cancelled");

        if (reason == null ||  reason.trim().length() < 5)
            throw new IllegalArgumentException(
                "Cancellation reason must have at least 5 characters");
    }

    private BigDecimal calculateCancellationFee(
            Reservation reservation,
            boolean waiveFee) {

        BigDecimal fee = BigDecimal.ZERO;

        long days = Duration.between(
            LocalDate.now().atStartOfDay(),
            reservation.getCheckInDate().atStartOfDay()
        ).toDays();

        if (!waiveFee) {

            if (days < 1)
                fee = reservation.getTotalAmount();

            else if (days < 3)
                fee = reservation.getTotalAmount()
                    .multiply(new BigDecimal("0.50"));

            else if (days < 7)
                fee = reservation.getRoomAmount().divide(
                    new BigDecimal(
                        Math.max(1, Duration.between(
                            reservation.getCheckInDate().atStartOfDay(),
                            reservation.getCheckOutDate().atStartOfDay()
                        ).toDays())
                    ),
                    2,
                    RoundingMode.HALF_UP
                );
        }

        return fee;
    }

    private void queueCancellationNotification(
            Reservation reservation,
            BigDecimal fee,
            BigDecimal refundAmount,
            boolean notifyGuest) {

        if (notifyGuest) {
            notifications.queueRaw(
                "TO=" + reservation.getGuest().getEmail()
                + "|SUBJECT=Reservation cancelled"
                + "|BODY=Cancellation fee EUR " + fee
                + ", refund EUR " + refundAmount
            );
        }
    }

    private void recordCancellationEvent(
            Long id,
            String reason,
            BigDecimal fee,
            BigDecimal refundAmount,
            String actor) {

        audit.record(new HotelEvent(
            "RESERVATION",
            id,
            "CANCELLED",
            actor,
            "reason=" + reason.trim()
                + ", fee=" + fee
                + ", refund=" + refundAmount,
            LocalDateTime.now()
        ));
    }

}
