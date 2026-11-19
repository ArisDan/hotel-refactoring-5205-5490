package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.CreateReservationRequest;
import org.junit.jupiter.api.*;
import org.mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
		Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		assertThrows(IllegalStateException.class,
				() -> manager.cancelReservation(5L, "changed plans", false, true, "test", false));

	}

	@Test
	void cancellationRequiresMeaningfulReason() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		assertThrows(IllegalArgumentException.class,
				() -> manager.cancelReservation(5L, "no", false, true, "test", false));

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

    // 1. Prepare request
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

    // 2. Create reservation
    Reservation result =
        manager.createReservation(request, "test");

    // 3. Verify reservation details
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

    // 4. Verify availability check
    verify(reservations).overlapping(
        1L,
        request.getCheckIn(),
        request.getCheckOut()
    );

    // 5. Verify pricing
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

    // 6. Verify deposit and payment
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

    // 7. Verify persistence
    verify(reservations, times(2)).save(same(result));

    assertNotNull(result.getCreatedAt());

    assertEquals(
        result.getCreatedAt(),
        result.getUpdatedAt()
    );

    // 8. Verify audit events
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

    // 9. Verify confirmation message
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
