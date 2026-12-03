package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.CreateReservationRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.GuestData;
import gr.uoi.cse.hotel.dto.PricingRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/** Intentionally oversized application service for a refactoring exercise. */
@Service
@Transactional
public class HotelManager {
	
	private static class PricingResult {

	    private final BigDecimal roomAmount;
	    private final BigDecimal extrasAmount;
	    private final BigDecimal discountAmount;
	    private final BigDecimal totalAmount;

	    public PricingResult(
	            BigDecimal roomAmount,
	            BigDecimal extrasAmount,
	            BigDecimal discountAmount,
	            BigDecimal totalAmount) {

	        this.roomAmount = roomAmount;
	        this.extrasAmount = extrasAmount;
	        this.discountAmount = discountAmount;
	        this.totalAmount = totalAmount;
	    }

	    public BigDecimal getRoomAmount() {
	        return roomAmount;
	    }

	    public BigDecimal getExtrasAmount() {
	        return extrasAmount;
	    }

	    public BigDecimal getDiscountAmount() {
	        return discountAmount;
	    }

	    public BigDecimal getTotalAmount() {
	        return totalAmount;
	    }
	}

	private final RoomRepository rooms;
	private final GuestRepository guests;
	private final ReservationRepository reservations;

	private final PaymentRepository payments;
	private final EventRepository events;
	private final List<String> outbox = new CopyOnWriteArrayList<>();

	public HotelManager(RoomRepository r, GuestRepository g, ReservationRepository b, PaymentRepository p,
			EventRepository e) {
		rooms = r;
		guests = g;
		reservations = b;
		payments = p;
		events = e;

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

	public BigDecimal quoteReservation(PricingRequest request) {

	    // 1. Validate room ID
	    if (request.getRoomId() == null)
	        throw new IllegalArgumentException("Room is required");

	    // 2. Validate reservation dates
	    if (request.getCheckIn() == null ||
	             request.getCheckOut() == null ||
	             !request.getCheckOut().isAfter(request.getCheckIn()))
	        throw new IllegalArgumentException(
	            "Check-out must be after check-in"
	        );

	    // 3. Retrieve room
	    Room room = rooms.findById(request.getRoomId())
	        .orElseThrow(() ->
	            new IllegalArgumentException("Room not found")
	        );

	    // 4. Validate room capacity
	    if (request.getAdults() < 1 ||
	            request.getAdults() + request.getChildren() >
	room.getCapacity())
	        throw new IllegalArgumentException(
	            "Guest count exceeds room capacity"
	        );

	    // 5. Calculate price using shared pricing logic (RF-03)
	    PricingResult price = calculateReservationPrice(
	        room,
	        request.isVip(),
	        request.getCheckIn(),
	        request.getCheckOut(),
	        request.getAdults(),
	        request.getChildren(),
	        request.isBreakfast(),
	        request.isParking(),
	        request.isTransfer(),
	        request.getPromoCode()
	    );

	    return price.getTotalAmount();
	}

	public Reservation createReservation(
	        CreateReservationRequest request,
	        String actor) {

	    validateReservationInput(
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

	    validateRoomAvailability(
	        room,
	        request.getRoomId(),
	        request.getCheckIn(),
	        request.getCheckOut(),
	        request.getAdults(),
	        request.getChildren()
	    );

	    PricingResult price = calculateReservationPrice(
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

	    Reservation r = buildReservation(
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
	
	private void validateReservationInput(
	        Long guestId,
	        Long roomId,
	        LocalDate checkIn,
	        LocalDate checkOut,
	        int adults,
	        int children,
	        String specialRequests,
	        String source) {

	    List<String> errors = new ArrayList<>();

	    if (guestId == null)
	        errors.add("Guest is required");

	    errors.addAll(collectCommonValidationErrors(
	        roomId, checkIn, checkOut,
	        adults, children, specialRequests, source
	    ));

	    if (!errors.isEmpty())
	        throw new IllegalArgumentException(
	            String.join("; ", errors));
	}
	
	private List<String> collectCommonValidationErrors(
	        Long roomId,
	        LocalDate checkIn,
	        LocalDate checkOut,
	        int adults,
	        int children,
	        String specialRequests,
	        String source) {

	    List<String> errors = new ArrayList<>();

	    if (roomId == null)
	        errors.add("Room is required");

	    if (checkIn == null)
	        errors.add("Check-in date is required");

	    if (checkOut == null)
	        errors.add("Check-out date is required");

	    if (checkIn != null && checkOut != null
	            && !checkOut.isAfter(checkIn))
	        errors.add("Check-out must be after check-in");

	    if (checkIn != null && checkIn.isBefore(LocalDate.now()))
	        errors.add("Check-in cannot be in the past");

	    if (adults < 1)
	        errors.add("At least one adult is required");

	    if (children < 0)
	        errors.add("Children cannot be negative");

	    if (specialRequests != null
	            && specialRequests.length() > 1000)
	        errors.add(
	            "Special requests must not exceed 1000 characters");

	    if (source == null || !List.of(
	            "DIRECT", "PHONE", "BOOKING_SITE", "AGENCY"
	        ).contains(source))
	        errors.add("A valid source is required");

	    return errors;
	}
	
	private void validateRoomAvailability(
	        Room room,
	        Long roomId,
	        LocalDate checkIn,
	        LocalDate checkOut,
	        int adults,
	        int children) {

	    if (!room.isActive())
	        throw new IllegalStateException(
	            "Inactive room cannot be reserved");

	    if (adults + children > room.getCapacity())
	        throw new IllegalArgumentException(
	            "Guest count exceeds room capacity");

	    if (!reservations.overlapping(
	            roomId, checkIn, checkOut).isEmpty())
	        throw new IllegalStateException(
	            "Room is not available for these dates");
	}
	
	private PricingResult calculateReservationPrice(
	        Room room,
	        Boolean vip,
	        LocalDate checkIn,
	        LocalDate checkOut,
	        int adults,
	        int children,
	        boolean breakfast,
	        boolean parking,
	        boolean airportTransfer,
	        String promoCode) {

	    long nights = Duration.between(
	        checkIn.atStartOfDay(),
	        checkOut.atStartOfDay()
	    ).toDays();

	    BigDecimal roomAmount = BigDecimal.ZERO;

	    for (int i = 0; i < nights; i++) {
	        LocalDate day = checkIn.plusDays(i);
	        BigDecimal rate = room.getBasePrice();
	        int month = day.getMonthValue();

	        if (month == 7 || month == 8)
	            rate = rate.multiply(new BigDecimal("1.40"));
	        else if (month == 6 || month == 9)
	            rate = rate.multiply(new BigDecimal("1.20"));

	        if (day.getDayOfWeek() == DayOfWeek.FRIDAY
	                || day.getDayOfWeek() == DayOfWeek.SATURDAY)
	            rate = rate.multiply(new BigDecimal("1.15"));

	        roomAmount = roomAmount.add(rate);
	    }

	    BigDecimal extras = BigDecimal.ZERO;

	    if (breakfast)
	        extras = extras.add(
	            new BigDecimal(12 * (adults + children) * nights)
	        );

	    if (parking)
	        extras = extras.add(new BigDecimal(8 * nights));

	    if (airportTransfer)
	        extras = extras.add(new BigDecimal("45"));

	    BigDecimal subtotal = roomAmount.add(extras);
	    BigDecimal discount = BigDecimal.ZERO;

	    if (vip)
	        discount = discount.add(
	            subtotal.multiply(new BigDecimal("0.10"))
	        );

	    if ("SUMMER10".equalsIgnoreCase(promoCode))
	        discount = discount.add(
	            roomAmount.multiply(new BigDecimal("0.10"))
	        );

	    if (nights >= 7)
	        discount = discount.add(
	            roomAmount.multiply(new BigDecimal("0.07"))
	        );

	    BigDecimal total = subtotal.subtract(discount)
	        .setScale(2, RoundingMode.HALF_UP);

	    return new PricingResult(
	        roomAmount,
	        extras,
	        discount,
	        total
	    );
	}
	
	private Reservation buildReservation(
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
	        PricingResult price,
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
	
	private void applyReservationDetails(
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
	        PricingResult price) {

	    r.setRoom(room);
	    r.setCheckInDate(checkIn);
	    r.setCheckOutDate(checkOut);
	    r.setAdults(adults);
	    r.setChildren(children);
	    r.setBreakfast(breakfast);
	    r.setParking(parking);
	    r.setAirportTransfer(airportTransfer);
	    r.setSpecialRequests(clean(specialRequests));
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
	
	private void processDeposit(
	        Reservation reservation,
	        BigDecimal deposit,
	        String paymentMethod,
	        String actor) {

	    if (deposit != null &&
	            deposit.compareTo(BigDecimal.ZERO) > 0) {

	        recordPaymentInternal(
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

	    events.save(new HotelEvent(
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
	        outbox.add(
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

	    Reservation r = getReservation(id);

	    validateUpdateInput(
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

	    PricingResult price = calculateReservationPrice(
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

	    applyReservationDetails(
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

	    events.save(new HotelEvent(
	        "RESERVATION",
	        id,
	        "UPDATED",
	        actor,
	        changes,
	        LocalDateTime.now()
	    ));

	    if (request.isNotifyGuest())
	        outbox.add(
	            "TO=" + r.getGuest().getEmail()
	            + "|SUBJECT=Reservation updated|BODY=" + changes
	        );

	    return r;
	}
	
	private void validateUpdateInput(
	        Long roomId,
	        LocalDate checkIn,
	        LocalDate checkOut,
	        int adults,
	        int children,
	        String specialRequests,
	        String source) {

	    List<String> errors = collectCommonValidationErrors(
	        roomId, checkIn, checkOut,
	        adults, children, specialRequests, source
	    );

	    if (!errors.isEmpty())
	        throw new IllegalArgumentException(
	            String.join("; ", errors));
	}

	public Reservation cancelReservation(
	        Long id,
	        CancellationRequest request,
	        String actor) {

	    Reservation r = getReservation(id);

	    validateCancellation(
	        r,
	        request.getReason()
	    );

	    BigDecimal fee = calculateCancellationFee(
	        r,
	        request.isWaiveFee()
	    );

	    BigDecimal refundAmount = processCancellationRefund(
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
	
	private BigDecimal processCancellationRefund(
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
	
	private void queueCancellationNotification(
	        Reservation reservation,
	        BigDecimal fee,
	        BigDecimal refundAmount,
	        boolean notifyGuest) {

	    if (notifyGuest) {
	        outbox.add(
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

	    events.save(new HotelEvent(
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

	public Reservation checkIn(Long id, int actualAdults, int actualChildren, String documentNumber,
			boolean roomInspected, String notes, String actor, boolean sendWelcome) {

		Reservation r = getReservation(id);
		if (r.getStatus() != ReservationStatus.CONFIRMED)
			throw new IllegalStateException("Only confirmed reservations can check in");
		if (!LocalDate.now().equals(r.getCheckInDate()))
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		if (actualAdults < 1 || actualAdults + actualChildren > r.getRoom().getCapacity())
			throw new IllegalArgumentException("Invalid guest count");
		if (documentNumber == null || documentNumber.trim().length() < 5)
			throw new IllegalArgumentException("Identity document is required");
		if (!roomInspected || !r.getRoom().isClean())
			throw new IllegalStateException("Room must be inspected and clean");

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
		events.save(new HotelEvent("RESERVATION", id, "CHECKED_IN", actor,
				"guests=" + (actualAdults + actualChildren) + ", notes=" + clean(notes), LocalDateTime.now()));
		if (sendWelcome)
			outbox.add("TO=" + r.getGuest().getEmail() + "|SUBJECT=Welcome|BODY=Welcome to our hotel. Room "
					+ r.getRoom().getNumber());
		return r;

	}

	public Reservation checkOut(Long id, BigDecimal minibar, BigDecimal damages, BigDecimal lateFee,
			String paymentMethod, String paymentReference, String actor, boolean emailInvoice) {

		Reservation r = getReservation(id);
		if (r.getStatus() != ReservationStatus.CHECKED_IN)
			throw new IllegalStateException("Only checked-in reservations can check out");
		if (minibar == null || minibar.signum() < 0 || damages == null || damages.signum() < 0 || lateFee == null
				|| lateFee.signum() < 0)
			throw new IllegalArgumentException("Charges cannot be negative");
		BigDecimal charges = minibar.add(damages).add(lateFee);
		r.setTotalAmount(r.getTotalAmount().add(charges));
		BigDecimal balance = r.getTotalAmount().subtract(r.getPaidAmount());
		if (balance.signum() > 0)
			recordPaymentInternal(r, balance, paymentMethod, paymentReference, actor);
		r.setStatus(ReservationStatus.CHECKED_OUT);
		r.setActualCheckOut(LocalDateTime.now());
		r.setUpdatedAt(LocalDateTime.now());
		r.getRoom().setClean(false);
		r.getGuest().setStays(r.getGuest().getStays() + 1);
		r.getGuest().setLoyaltyPoints(r.getGuest().getLoyaltyPoints() + r.getTotalAmount().intValue() / 10);
		reservations.save(r);
		rooms.save(r.getRoom());
		guests.save(r.getGuest());
		events.save(new HotelEvent("RESERVATION", id, "CHECKED_OUT", actor,
				"extra charges=" + charges + ", total=" + r.getTotalAmount(), LocalDateTime.now()));
		if (emailInvoice)
			outbox.add("TO=" + r.getGuest().getEmail() + "|SUBJECT=Invoice " + r.getCode() + "|BODY=Total EUR "
					+ r.getTotalAmount() + ", paid EUR " + r.getPaidAmount());
		return r;

	}

	public Payment recordPayment(Long id, BigDecimal amount, String method, String reference, String actor,
			boolean sendReceipt) {
		Reservation r = getReservation(id);
		Payment p = recordPaymentInternal(r, amount, method, reference, actor);
		if (sendReceipt)
			outbox.add("TO=" + r.getGuest().getEmail() + "|SUBJECT=Payment receipt|BODY=Received EUR " + amount
					+ " for " + r.getCode());
		return p;

	}

	private Payment recordPaymentInternal(Reservation r, BigDecimal amount, String method, String reference,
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
		events.save(new HotelEvent("PAYMENT", p.getId(), "RECEIVED", actor,
				"reservation=" + r.getCode() + ", amount=" + amount, LocalDateTime.now()));
		return p;

	}

	public Guest createGuest(
	        GuestData data,
	        String actor,
	        boolean sendWelcome) {

	    // Extract guest information from DTO
	    String firstName = data.getFirstName();
	    String lastName = data.getLastName();
	    String email = data.getEmail();
	    String phone = data.getPhone();
	    String country = data.getCountry();
	    String documentNumber = data.getDocumentNumber();
	    boolean vip = data.isVip();

	    // Validate guest information
	    validateGuestInput(
	        firstName,
	        lastName,
	        email,
	        phone,
	        country,
	        null
	    );

	    // Create guest
	    Guest g = new Guest(
	        firstName.trim(),
	        lastName.trim(),
	        email.trim().toLowerCase(),
	        clean(phone),
	        country.trim(),
	        clean(documentNumber)
	    );

	    g.setVip(vip);

	    // Save guest
	    g = guests.save(g);

	    // Record audit event
	    events.save(new HotelEvent(
	        "GUEST",
	        g.getId(),
	        "CREATED",
	        actor,
	        "email=" + g.getEmail() + ", vip=" + vip,
	        LocalDateTime.now()
	    ));

	    // Queue welcome notification
	    if (sendWelcome) {
	        outbox.add(
	            "TO=" + g.getEmail()
	            + "|SUBJECT=Welcome"
	            + "|BODY=Welcome " + g.getFirstName()
	        );
	    }

	    return g;
	}
	
	private void validateGuestInput(
	        String firstName,
	        String lastName,
	        String email,
	        String phone,
	        String country,
	        Long currentGuestId) {

	    List<String> errors = new ArrayList<>();

	    // Validate first name
	    if (firstName == null || firstName.trim().length() < 2)
	        errors.add("First name must contain at least 2 characters");

	    // Validate last name
	    if (lastName == null || lastName.trim().length() < 2)
	        errors.add("Last name must contain at least 2 characters");

	    // Validate email format
	    if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
	        errors.add("Valid email is required");

	    // Check email uniqueness
	    if (email != null) {
	        Optional<Guest> existing =
	            guests.findByEmailIgnoreCase(email.trim());

	        if (existing.isPresent() &&
	                (currentGuestId == null ||
	                 !existing.get().getId().equals(currentGuestId))) {

	            errors.add("Email already registered");
	        }
	    }

	    // Validate phone
	    if (phone != null && !phone.isBlank() &&
	            !phone.matches("[+0-9 ()-]{7,25}"))
	        errors.add("Invalid phone");

	    // Validate country
	    if (country == null || country.isBlank())
	        errors.add("Country is required");

	    // Throw combined validation errors
	    if (!errors.isEmpty())
	        throw new IllegalArgumentException(
	            String.join("; ", errors)
	        );
	}

	public Guest updateGuest(
	        Long id,
	        GuestData data,
	        String actor,
	        boolean sendNotice) {

	    // Retrieve existing guest
	    Guest g = getGuest(id);

	    // Extract guest information from DTO
	    String firstName = data.getFirstName();
	    String lastName = data.getLastName();
	    String email = data.getEmail();
	    String phone = data.getPhone();
	    String country = data.getCountry();
	    String documentNumber = data.getDocumentNumber();
	    boolean vip = data.isVip();

	    // Validate guest information
	    validateGuestInput(
	        firstName,
	        lastName,
	        email,
	        phone,
	        country,
	        id
	    );

	    // Record email change
	    String changes = g.getEmail() + "->" + email;

	    // Update guest information
	    g.setFirstName(firstName.trim());
	    g.setLastName(lastName.trim());
	    g.setEmail(email.trim().toLowerCase());
	    g.setPhone(clean(phone));
	    g.setCountry(country.trim());
	    g.setDocumentNumber(clean(documentNumber));
	    g.setVip(vip);

	    // Save changes
	    guests.save(g);

	    // Record audit event
	    events.save(new HotelEvent(
	        "GUEST",
	        id,
	        "UPDATED",
	        actor,
	        changes,
	        LocalDateTime.now()
	    ));

	    // Queue profile update notification
	    if (sendNotice) {
	        outbox.add(
	            "TO=" + g.getEmail()
	            + "|SUBJECT=Profile updated"
	            + "|BODY=Your guest profile was updated"
	        );
	    }

	    return g;
	}

	public String managementReport(LocalDate from, LocalDate to, boolean includeCancelled, boolean details,
			String format) {
		if (from == null || to == null || to.isBefore(from))
			throw new IllegalArgumentException("Invalid report dates");
		List<Reservation> list = reservations.findAllByOrderByCheckInDateDesc().stream()
				.filter(r -> !r.getCheckInDate().isBefore(from) && !r.getCheckInDate().isAfter(to))
				.filter(r -> includeCancelled || r.getStatus() != ReservationStatus.CANCELLED).toList();
		BigDecimal revenue = list.stream().filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
				.map(Reservation::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
		long nights = list.stream().mapToLong(
				r -> Duration.between(r.getCheckInDate().atStartOfDay(), r.getCheckOutDate().atStartOfDay()).toDays())
				.sum();
		StringBuilder b = new StringBuilder();
		if ("CSV".equalsIgnoreCase(format)) {
			b.append("code,guest,room,arrival,status,total\n");
			for (Reservation r : list)
				b.append(r.getCode()).append(',').append(r.getGuest().getFullName()).append(',')
						.append(r.getRoom().getNumber()).append(',').append(r.getCheckInDate()).append(',')
						.append(r.getStatus()).append(',').append(r.getTotalAmount()).append('\n');

		} else {
			b.append("HOTEL MANAGEMENT REPORT\nPeriod: ").append(from).append(" - ").append(to)
					.append("\nReservations: ").append(list.size()).append("\nRoom nights: ").append(nights)
					.append("\nRevenue: EUR ").append(revenue).append('\n');
			if (details)
				for (Reservation r : list)
					b.append(r.getCode()).append(" | ").append(r.getGuest().getFullName()).append(" | room ")
							.append(r.getRoom().getNumber()).append(" | ").append(r.getStatus()).append(" | EUR ")
							.append(r.getTotalAmount()).append('\n');

		}
		events.save(new HotelEvent("REPORT", null, "GENERATED", "manager",
				"period=" + from + "/" + to + ", rows=" + list.size(), LocalDateTime.now()));
		return b.toString();

	}

	public void markRoomClean(Long id, boolean inspected, String employee) {
		Room r = rooms.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
		if (!inspected)
			throw new IllegalArgumentException("Room inspection is required");
		r.setClean(true);
		rooms.save(r);
		events.save(new HotelEvent("ROOM", id, "CLEANED", employee, "room=" + r.getNumber(), LocalDateTime.now()));

	}

	public Reservation getReservation(Long id) {
		return reservations.findById(id).orElseThrow(() -> new IllegalArgumentException("Reservation not found"));

	}

	public Guest getGuest(Long id) {
		return guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));

	}

	public List<Room> allRooms() {
		return rooms.findAll();

	}

	public List<Room> activeRooms() {
		return rooms.findByActiveTrueOrderByNumber();

	}

	public List<Guest> allGuests() {
		return guests.findAllByOrderByLastNameAscFirstNameAsc();

	}

	public List<Reservation> allReservations() {
		return reservations.findAllByOrderByCheckInDateDesc();

	}

	public List<Payment> payments(Long id) {
		return payments.findByReservationIdOrderByPaidAt(id);

	}

	public List<HotelEvent> events() {
		return events.findTop100ByOrderByOccurredAtDesc();

	}

	public List<String> outbox() {
		return List.copyOf(outbox);

	}

	public void clearOutbox() {
		outbox.clear();

	}

	private String clean(String s) {
		return s == null || s.isBlank() ? null : s.trim();

	}

}
