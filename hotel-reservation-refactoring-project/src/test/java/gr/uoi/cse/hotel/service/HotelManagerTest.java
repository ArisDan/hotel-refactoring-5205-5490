package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.CreateReservationRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.dto.CancellationRequest;
import org.junit.jupiter.api.*;
import org.mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.time.LocalDateTime;


class HotelManagerTest {

	RoomRepository rooms = mock(RoomRepository.class);
	GuestRepository guests = mock(GuestRepository.class);
	ReservationRepository reservations = mock(ReservationRepository.class);
	PaymentRepository payments = mock(PaymentRepository.class);
	EventRepository events = mock(EventRepository.class);
	HotelManager manager;

	Room room;
	Guest guest;

	@BeforeEach
	void setup() {
		manager = new HotelManager(rooms, guests, reservations, payments, events);
		room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
		when(rooms.findById(1L)).thenReturn(Optional.of(room));
		when(guests.findById(1L)).thenReturn(Optional.of(guest));
		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of());
		when(reservations.save(any())).thenAnswer(x -> x.getArgument(0));
		when(guests.save(any())).thenAnswer(x -> x.getArgument(0));
		when(payments.save(any())).thenAnswer(x -> x.getArgument(0));

	}

	@Test
	void rejectsDepartureBeforeArrival() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> manager.quoteReservation(1L,
				LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 3), 1, 0, false, false, false, null, false));
		assertTrue(e.getMessage().contains("Check-out"));

	}

	@Test
	void rejectsCapacityOverflow() {
		assertThrows(IllegalArgumentException.class, () -> manager.quoteReservation(1L, LocalDate.of(2027, 1, 4),
				LocalDate.of(2027, 1, 6), 2, 1, false, false, false, null, false));

	}

	@Test
	void calculatesTwoOrdinaryWeekNights() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("200.00"), result);

	}

	@Test
	void addsBreakfastPerPersonPerNight() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 2, 0, true,
				false, false, null, false);
		assertEquals(new BigDecimal("248.00"), result);

	}

	@Test
	void appliesVipDiscountToRoomAndExtras() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 1, 0, true,
				false, false, null, true);
		assertEquals(new BigDecimal("201.60"), result);

	}

	@Test
	void includesFridayWeekendSurcharge() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("115.00"), result);

	}

	@Test
	void detectsOverlappingReservation() {

	    when(reservations.overlapping(anyLong(), any(), any()))
	        .thenReturn(List.of(new Reservation()));

	    CreateReservationRequest request = validCreateRequest();

	    assertThrows(
	        IllegalStateException.class,
	        () -> manager.createReservation(request, "test")
	    );
	}
	
	private CreateReservationRequest validCreateRequest() {

	    CreateReservationRequest request =
	        new CreateReservationRequest();

	    request.setGuestId(1L);
	    request.setRoomId(1L);
	    request.setCheckIn(LocalDate.now().plusDays(30));
	    request.setCheckOut(LocalDate.now().plusDays(32));
	    request.setAdults(1);
	    request.setChildren(0);
	    request.setSource("DIRECT");
	    request.setDeposit(BigDecimal.ZERO);
	    request.setPaymentMethod("CARD");
	    request.setSendConfirmation(true);

	    return request;
	}

	@Test
	void createsPendingReservationWithoutDeposit() {

	    CreateReservationRequest request = validCreateRequest();
	    request.setSpecialRequests("quiet");

	    Reservation result =
	        manager.createReservation(request, "test");

	    assertEquals(
	        ReservationStatus.PENDING,
	        result.getStatus()
	    );

	    assertEquals(
	        PaymentStatus.UNPAID,
	        result.getPaymentStatus()
	    );

	    assertEquals(BigDecimal.ZERO, result.getPaidAmount());
	    assertEquals(1, manager.outbox().size());

	    verify(events).save(any(HotelEvent.class));
	}

	@Test
	void paymentConfirmsPendingReservation() {
		Reservation r = reservation(ReservationStatus.PENDING, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.recordPayment(5L, new BigDecimal("50"), "CARD", "TX-1", "test", false);
		assertEquals(ReservationStatus.CONFIRMED, r.getStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, r.getPaymentStatus());
		assertEquals(new BigDecimal("50"), r.getPaidAmount());

	}

	@Test
	void fullPaymentMarksReservationPaid() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		r.setPaidAmount(new BigDecimal("50"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.recordPayment(5L, new BigDecimal("150"), "CASH", "RCPT-1", "test", false);
		assertEquals(PaymentStatus.PAID, r.getPaymentStatus());

	}

	@Test
	void cannotCancelCheckedInStay() {

	    Reservation r = reservation(
	        ReservationStatus.CHECKED_IN,
	        new BigDecimal("200")
	    );

	    when(reservations.findById(5L))
	        .thenReturn(Optional.of(r));

	    CancellationRequest request =
	        new CancellationRequest();

	    request.setReason("changed plans");
	    request.setWaiveFee(false);
	    request.setRefund(true);
	    request.setNotifyGuest(false);

	    assertThrows(
	        IllegalStateException.class,
	        () -> manager.cancelReservation(5L, request, "test")
	    );
	}

	@Test
	void cancellationRequiresMeaningfulReason() {

	    Reservation r = reservation(
	        ReservationStatus.CONFIRMED,
	        new BigDecimal("200")
	    );

	    when(reservations.findById(5L))
	        .thenReturn(Optional.of(r));

	    CancellationRequest request =
	        new CancellationRequest();

	    request.setReason("no");
	    request.setWaiveFee(false);
	    request.setRefund(true);
	    request.setNotifyGuest(false);

	    assertThrows(
	        IllegalArgumentException.class,
	        () -> manager.cancelReservation(5L, request, "test")
	    );
	}

	@Test
	void checkoutAddsChargesAndLoyaltyPoints() {
		Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		r.setPaidAmount(new BigDecimal("200"));
		r.setPaymentStatus(PaymentStatus.PAID);
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.checkOut(5L, new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"), "CARD", "OUT-1", "test",
				false);
		assertEquals(new BigDecimal("215"), r.getTotalAmount());
		assertEquals(ReservationStatus.CHECKED_OUT, r.getStatus());
		assertEquals(1, guest.getStays());
		assertEquals(21, guest.getLoyaltyPoints());

	}

	@Test
	void reportRejectsReversedPeriod() {
		assertThrows(IllegalArgumentException.class, () -> manager.managementReport(LocalDate.of(2027, 2, 2),
				LocalDate.of(2027, 2, 1), false, true, "TEXT"));

	}
	
	@Test
	void rejectsReservationWithoutGuest() {

	    CreateReservationRequest request =
	        new CreateReservationRequest();

	    request.setGuestId(null);
	    request.setRoomId(1L);
	    request.setCheckIn(LocalDate.now().plusDays(1));
	    request.setCheckOut(LocalDate.now().plusDays(3));
	    request.setAdults(1);
	    request.setChildren(0);
	    request.setSource("DIRECT");
	    request.setDeposit(BigDecimal.ZERO);
	    request.setPaymentMethod("CARD");
	    request.setSendConfirmation(false);

	    IllegalArgumentException exception = assertThrows(
	        IllegalArgumentException.class,
	        () -> manager.createReservation(request, "test")
	    );

	    assertEquals(
	        "Guest is required",
	        exception.getMessage()
	    );

	    verifyNoInteractions(guests, rooms);
	}
	

	@Test
	void createReservationFullProcessTest() {
	
	    guest.setVip(true);
	
	    CreateReservationRequest request =
	        new CreateReservationRequest();
	
	    request.setGuestId(1L);
	    request.setRoomId(1L);
	    request.setCheckIn(LocalDate.of(2030, 2, 4));
	    request.setCheckOut(LocalDate.of(2030, 2, 6));
	    request.setAdults(1);
	    request.setChildren(0);
	    request.setBreakfast(true);
	    request.setParking(true);
	    request.setAirportTransfer(true);
	    request.setSpecialRequests(" quiet ");
	    request.setSource("DIRECT");
	    request.setPromoCode("SUMMER10");
	    request.setDeposit(new BigDecimal("50"));
	    request.setPaymentMethod("CARD");
	    request.setSendConfirmation(true);
	
	    Reservation result =
	        manager.createReservation(request, "test");
	
	    assertNotNull(result);
	    assertTrue(result.getCode().startsWith("RSV-"));
	
	    assertSame(guest, result.getGuest());
	    assertSame(room, result.getRoom());
	
	    assertEquals(
	        request.getCheckIn(),
	        result.getCheckInDate()
	    );
	
	    assertEquals(
	        request.getCheckOut(),
	        result.getCheckOutDate()
	    );
	
	    assertEquals(1, result.getAdults());
	    assertEquals(0, result.getChildren());
	
	    assertTrue(result.isBreakfast());
	    assertTrue(result.isParking());
	    assertTrue(result.isAirportTransfer());
	
	    assertEquals("quiet", result.getSpecialRequests());
	    assertEquals("DIRECT", result.getSource());

	    verify(reservations).overlapping(
	        1L,
	        request.getCheckIn(),
	        request.getCheckOut()
	    );

	    assertEquals(
	        new BigDecimal("200.00"),
	        result.getRoomAmount()
	    );
	
	    assertEquals(
	        0,
	        new BigDecimal("85").compareTo(
	            result.getExtrasAmount()
	        )
	    );
	
	    assertEquals(
	        0,
	        new BigDecimal("48.50").compareTo(
	            result.getDiscountAmount()
	        )
	    );
	
	    assertEquals(
	        new BigDecimal("236.50"),
	        result.getTotalAmount()
	    );

	    assertEquals(
	        ReservationStatus.CONFIRMED,
	        result.getStatus()
	    );
	
	    assertEquals(
	        PaymentStatus.PARTIALLY_PAID,
	        result.getPaymentStatus()
	    );
	
	    assertEquals(
	        new BigDecimal("50"),
	        result.getPaidAmount()
	    );
	
	    ArgumentCaptor<Payment> paymentCaptor =
	        ArgumentCaptor.forClass(Payment.class);
	
	    verify(payments).save(paymentCaptor.capture());
	
	    Payment payment = paymentCaptor.getValue();
	
	    assertSame(result, payment.getReservation());
	    assertEquals(new BigDecimal("50"), payment.getAmount());
	    assertEquals("CARD", payment.getMethod());
	
	    assertEquals(
	        "DEPOSIT-" + result.getCode(),
	        payment.getReference()
	    );
	
	    assertFalse(payment.isRefund());

	    verify(reservations, times(2)).save(same(result));
	
	    assertNotNull(result.getCreatedAt());
	
	    assertEquals(
	        result.getCreatedAt(),
	        result.getUpdatedAt()
	    );

	    ArgumentCaptor<HotelEvent> eventCaptor =
	        ArgumentCaptor.forClass(HotelEvent.class);
	
	    verify(events, times(2)).save(eventCaptor.capture());
	
	    List<HotelEvent> savedEvents =
	        eventCaptor.getAllValues();
	
	    HotelEvent paymentEvent = savedEvents.get(0);
	    HotelEvent creationEvent = savedEvents.get(1);
	
	    assertEquals("PAYMENT", paymentEvent.getEntityType());
	    assertEquals("RECEIVED", paymentEvent.getAction());
	
	    assertEquals(
	        "RESERVATION",
	        creationEvent.getEntityType()
	    );
	
	    assertEquals("CREATED", creationEvent.getAction());
	    assertEquals("test", creationEvent.getActor());
	
	    assertEquals(
	        "room=102, total=236.50",
	        creationEvent.getDetails()
	    );
	
	    assertEquals(
	        result.getCreatedAt(),
	        creationEvent.getOccurredAt()
	    );

	    String expectedMessage =
	        "TO=maria@example.com"
	        + "|SUBJECT=Reservation " + result.getCode()
	        + "|BODY=Stay " + request.getCheckIn()
	        + " to " + request.getCheckOut()
	        + ", total EUR 236.50";
	
	    assertEquals(
	        List.of(expectedMessage),
	        manager.outbox()
	    );
	}
	
	
	@Test
	void updateReservationFullProcessTest() {

	    Reservation original = reservation(
	        ReservationStatus.CONFIRMED,
	        new BigDecimal("200.00")
	    );
	
	    ReflectionTestUtils.setField(original, "id", 5L);
	
	    original.setCode("RSV-X");
	    original.setCheckInDate(LocalDate.of(2030, 1, 10));
	    original.setCheckOutDate(LocalDate.of(2030, 1, 12));
	    original.setPaidAmount(new BigDecimal("50"));
	    original.setPaymentStatus(PaymentStatus.PARTIALLY_PAID);
	
	    LocalDateTime createdAt =
	        LocalDateTime.of(2026, 11, 1, 10, 0);
	
	    original.setCreatedAt(createdAt);
	    guest.setVip(true);
	
	    when(reservations.findById(5L))
	        .thenReturn(Optional.of(original));

	    Room newRoom = new Room(
	        "205",
	        RoomType.DOUBLE,
	        2,
	        new BigDecimal("100")
	    );
	
	    when(rooms.findById(2L))
	        .thenReturn(Optional.of(newRoom));

	    UpdateReservationRequest request =
	        new UpdateReservationRequest();
	
	    request.setRoomId(2L);
	    request.setCheckIn(LocalDate.of(2030, 2, 4));
	    request.setCheckOut(LocalDate.of(2030, 2, 6));
	    request.setAdults(1);
	    request.setChildren(0);
	    request.setBreakfast(true);
	    request.setParking(true);
	    request.setAirportTransfer(true);
	    request.setSpecialRequests(" quiet ");
	    request.setSource("DIRECT");
	    request.setPromoCode("SUMMER10");
	    request.setNotifyGuest(true);

	    when(reservations.overlapping(
	        2L, request.getCheckIn(), request.getCheckOut()
	    )).thenReturn(List.of(original));

	    Reservation updated =
	        manager.updateReservation(5L, request, "test");

	    assertSame(original, updated);
	    assertEquals("RSV-X", updated.getCode());
	    assertSame(guest, updated.getGuest());
	    assertSame(newRoom, updated.getRoom());
	
	    assertEquals(
	        request.getCheckIn(),
	        updated.getCheckInDate()
	    );
	
	    assertEquals(
	        request.getCheckOut(),
	        updated.getCheckOutDate()
	    );
	
	    assertEquals(1, updated.getAdults());
	    assertEquals(0, updated.getChildren());
	
	    assertTrue(updated.isBreakfast());
	    assertTrue(updated.isParking());
	    assertTrue(updated.isAirportTransfer());
	
	    assertEquals("quiet", updated.getSpecialRequests());
	    assertEquals("DIRECT", updated.getSource());

	    verify(reservations).overlapping(
	        2L,
	        request.getCheckIn(),
	        request.getCheckOut()
	    );

	    assertEquals(
	        new BigDecimal("200.00"),
	        updated.getRoomAmount()
	    );
	
	    assertEquals(
	        0,
	        new BigDecimal("85").compareTo(
	            updated.getExtrasAmount()
	        )
	    );
	
	    assertEquals(
	        new BigDecimal("48.50"),
	        updated.getDiscountAmount()
	    );
	
	    assertEquals(
	        new BigDecimal("236.50"),
	        updated.getTotalAmount()
	    );

	    assertEquals(
	        ReservationStatus.CONFIRMED,
	        updated.getStatus()
	    );
	
	    assertEquals(
	        PaymentStatus.PARTIALLY_PAID,
	        updated.getPaymentStatus()
	    );
	
	    assertEquals(
	        new BigDecimal("50"),
	        updated.getPaidAmount()
	    );
	
	    verifyNoInteractions(payments);

	    verify(reservations).save(same(original));
	
	    assertEquals(createdAt, updated.getCreatedAt());
	    assertNotNull(updated.getUpdatedAt());

	    ArgumentCaptor<HotelEvent> eventCaptor =
	        ArgumentCaptor.forClass(HotelEvent.class);
	
	    verify(events).save(eventCaptor.capture());
	
	    HotelEvent event = eventCaptor.getValue();
	
	    assertEquals("RESERVATION", event.getEntityType());
	    assertEquals(5L, event.getEntityId());
	    assertEquals("UPDATED", event.getAction());
	    assertEquals("test", event.getActor());
	
	    String expectedChanges =
	        "room=102->205"
	        + ", dates=2030-01-10/2030-01-12"
	        + "->2030-02-04/2030-02-06"
	        + ", total=200.00->236.50";
	
	    assertEquals(expectedChanges, event.getDetails());
	    assertNotNull(event.getOccurredAt());

	    String expectedMessage =
	        "TO=maria@example.com"
	        + "|SUBJECT=Reservation updated"
	        + "|BODY=" + expectedChanges;
	
	    assertEquals(
	        List.of(expectedMessage),
	        manager.outbox()
	    );
	}
	
	@Test
	void cancelReservationFullProcessTest() {

	    Reservation r = reservation(
	        ReservationStatus.CONFIRMED,
	        new BigDecimal("200.00")
	    );

	    r.setPaidAmount(new BigDecimal("180.00"));
	    r.setPaymentStatus(PaymentStatus.PARTIALLY_PAID);

	    r.setCheckInDate(LocalDate.now().plusDays(2));
	    r.setCheckOutDate(LocalDate.now().plusDays(4));

	    when(reservations.findById(5L))
	        .thenReturn(Optional.of(r));

	    CancellationRequest request =
	        new CancellationRequest();

	    request.setReason("changed plans");
	    request.setWaiveFee(false);
	    request.setRefund(true);
	    request.setNotifyGuest(true);

	    Reservation result =
	        manager.cancelReservation(5L, request, "test");

	    BigDecimal expectedFee =
	        new BigDecimal("200.00")
	            .multiply(new BigDecimal("0.50"));

	    BigDecimal expectedRefund =
	        new BigDecimal("180.00").subtract(expectedFee);

	    assertSame(r, result);

	    assertEquals(
	        ReservationStatus.CANCELLED,
	        result.getStatus()
	    );

	    assertEquals(
	        PaymentStatus.REFUNDED,
	        result.getPaymentStatus()
	    );

	    assertEquals(
	        0,
	        expectedFee.compareTo(result.getPaidAmount())
	    );

	    assertEquals(
	        new BigDecimal("200.00"),
	        result.getTotalAmount()
	    );

	    assertNotNull(result.getUpdatedAt());

	    ArgumentCaptor<Payment> paymentCaptor =
	        ArgumentCaptor.forClass(Payment.class);

	    verify(payments).save(paymentCaptor.capture());

	    Payment payment = paymentCaptor.getValue();

	    assertSame(r, payment.getReservation());

	    assertEquals(
	        0,
	        expectedRefund.negate()
	            .compareTo(payment.getAmount())
	    );

	    assertEquals("REFUND", payment.getMethod());

	    assertEquals(
	        "CANCEL-" + r.getCode(),
	        payment.getReference()
	    );

	    assertTrue(payment.isRefund());
	    assertNotNull(payment.getPaidAt());

	    verify(reservations).save(same(r));

	    ArgumentCaptor<HotelEvent> eventCaptor =
	        ArgumentCaptor.forClass(HotelEvent.class);

	    verify(events).save(eventCaptor.capture());

	    HotelEvent event = eventCaptor.getValue();

	    assertEquals("RESERVATION", event.getEntityType());
	    assertEquals(5L, event.getEntityId());
	    assertEquals("CANCELLED", event.getAction());
	    assertEquals("test", event.getActor());

	    String expectedDetails =
	        "reason=changed plans"
	        + ", fee=" + expectedFee
	        + ", refund=" + expectedRefund;

	    assertEquals(expectedDetails, event.getDetails());
	    assertNotNull(event.getOccurredAt());

	    String expectedMessage =
	        "TO=maria@example.com"
	        + "|SUBJECT=Reservation cancelled"
	        + "|BODY=Cancellation fee EUR " + expectedFee
	        + ", refund EUR " + expectedRefund;

	    assertEquals(
	        List.of(expectedMessage),
	        manager.outbox()
	    );
	}

	private Reservation reservation(ReservationStatus status, BigDecimal total) {
		Reservation r = new Reservation();
		r.setGuest(guest);
		r.setRoom(room);
		r.setCode("RSV-X");
		r.setStatus(status);
		r.setPaymentStatus(PaymentStatus.UNPAID);
		r.setPaidAmount(BigDecimal.ZERO);
		r.setTotalAmount(total);
		r.setRoomAmount(total);
		r.setCheckInDate(LocalDate.now().plusDays(10));
		r.setCheckOutDate(LocalDate.now().plusDays(12));
		return r;

	}
}
