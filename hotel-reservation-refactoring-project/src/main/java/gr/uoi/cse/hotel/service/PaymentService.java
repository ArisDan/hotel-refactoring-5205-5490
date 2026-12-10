package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class PaymentService {

    private final ReservationQueryService queries;
    private final ReservationRepository reservations;
    private final PaymentRepository payments;
    private final NotificationService notifications;
    private final AuditService audit;

    public PaymentService(ReservationQueryService queries, ReservationRepository reservations,
             PaymentRepository payments, NotificationService notifications, AuditService audit) {
            this.queries = queries;
            this.reservations = reservations;
            this.payments = payments;
            this.notifications = notifications;
            this.audit = audit;
        }

    public Payment recordPayment(Long id, BigDecimal amount, String method, String reference, String actor,
    		boolean sendReceipt) {
    	Reservation r = queries.getReservation(id);
    	Payment p = recordPaymentInternal(r, amount, method, reference, actor);
    	if (sendReceipt) {
    	    notifications.queueMessage(
    	        r.getGuest().getEmail(),
    	        "Payment receipt",
    	        "Received EUR " + amount
    	            + " for " + r.getCode()
    	    );
    	}
    	return p;

    }

    Payment recordPaymentInternal(Reservation r, BigDecimal amount, String method, String reference,
    		String actor) {
    	if (amount == null || amount.signum() <= 0)
    		throw new IllegalArgumentException("Payment amount must be positive");
    	if (method == null || !List.of("CASH", "CARD", "BANK_TRANSFER").contains(method))
    		throw new IllegalArgumentException("Invalid payment method");
    	if (reference == null || reference.isBlank())
    		throw new IllegalArgumentException("Payment reference is required");
    	Payment p = payments.save(new Payment(r, amount, method, reference.trim(), LocalDateTime.now(), false));
    	r.setPaidAmount(r.getPaidAmount().add(amount));
    	r.setPaymentStatus(r.getPaidAmount().compareTo(r.getTotalAmount()) >= 0 ? PaymentStatus.PAID
    			: PaymentStatus.PARTIALLY_PAID);
    	if (r.getStatus() == ReservationStatus.PENDING)
    		r.setStatus(ReservationStatus.CONFIRMED);
    	reservations.save(r);
    	audit.recordEvent(
    		    "PAYMENT",
    		    p.getId(),
    		    "RECEIVED",
    		    actor,
    		    "reservation=" + r.getCode() + ", amount=" + amount,
    		    LocalDateTime.now()
    		);
    	return p;

    }

    BigDecimal processCancellationRefund(
            Reservation reservation,
            BigDecimal fee,
            boolean refund) {

        BigDecimal refundAmount = reservation.getPaidAmount()
            .subtract(fee)
            .max(BigDecimal.ZERO);

        if (refund && refundAmount.compareTo(BigDecimal.ZERO) > 0) {

            payments.save(new Payment(
                reservation,
                refundAmount.negate(),
                "REFUND",
                "CANCEL-" + reservation.getCode(),
                LocalDateTime.now(),
                true
            ));

            reservation.setPaidAmount(
                reservation.getPaidAmount().subtract(refundAmount)
            );

            reservation.setPaymentStatus(PaymentStatus.REFUNDED);
        }

        return refundAmount;
    }

    public List<Payment> payments(Long id) {
    	return payments.findByReservationIdOrderByPaidAt(id);

    }

}
