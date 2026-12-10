package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * RF-12: Compatibility facade. Existing controllers/tests keep using HotelManager;
 * business responsibilities live in extracted collaborator classes.
 * Transactional boundary remains on the original Spring-managed entry point.
 */
@Service
@Transactional
public class HotelManager {
    private final ReservationQueryService queries;
    private final ReservationService reservationService;
    private final PricingService pricingService;
    private final CancellationService cancellationService;
    private final StayService stayService;
    private final PaymentService paymentService;
    private final GuestService guestService;
    private final RoomService roomService;
    private final ReportService reportService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public HotelManager(RoomRepository r, GuestRepository g, ReservationRepository b,
                        PaymentRepository p, EventRepository e) {
        notificationService = new NotificationService();
        auditService = new AuditService(e);
        queries = new ReservationQueryService(b);
        pricingService = new PricingService(r);
        paymentService = new PaymentService(queries, b, p, notificationService, auditService);
        ReservationValidationService validation = new ReservationValidationService(b);
        ReservationDetailsService details = new ReservationDetailsService(b);
        reservationService = new ReservationService(r, g, b, queries, validation, details,
                pricingService, paymentService, notificationService, auditService);
        cancellationService = new CancellationService(queries, b, paymentService,
                notificationService, auditService);
        stayService = new StayService(queries, b, g, r, paymentService,
                notificationService, auditService);
        guestService = new GuestService(g, notificationService, auditService);
        roomService = new RoomService(r, auditService);
        reportService = new ReportService(b, auditService);
    }

    public List<Reservation> searchReservations(String query, String status, LocalDate from,
            LocalDate to, String source, boolean unpaidOnly) {
        return queries.searchReservations(query, status, from, to, source, unpaidOnly);
    }

    public BigDecimal quoteReservation(PricingRequest request) {
        return pricingService.quoteReservation(request);
    }

    public Reservation createReservation(CreateReservationRequest request, String actor) {
        return reservationService.createReservation(request, actor);
    }

    public Reservation updateReservation(Long id, UpdateReservationRequest request, String actor) {
        return reservationService.updateReservation(id, request, actor);
    }

    public Reservation cancelReservation(Long id, CancellationRequest request, String actor) {
        return cancellationService.cancelReservation(id, request, actor);
    }

    public Reservation checkIn(Long id, CheckInRequest request, String actor) {
        return stayService.checkIn(id, request, actor);
    }

    public Reservation checkOut(Long id, CheckOutRequest request, String actor) {
        return stayService.checkOut(id, request, actor);
    }

    public Payment recordPayment(Long id, BigDecimal amount, String method, String reference,
            String actor, boolean sendReceipt) {
        return paymentService.recordPayment(id, amount, method, reference, actor, sendReceipt);
    }

    public Guest createGuest(GuestData data, String actor, boolean sendWelcome) {
        return guestService.createGuest(data, actor, sendWelcome);
    }

    public Guest updateGuest(Long id, GuestData data, String actor, boolean sendNotice) {
        return guestService.updateGuest(id, data, actor, sendNotice);
    }

    public String managementReport(LocalDate from, LocalDate to,
            boolean includeCancelled, boolean details, String format) {
        return reportService.managementReport(from, to, includeCancelled, details, format);
    }

    public void markRoomClean(Long id, boolean inspected, String employee) {
        roomService.markRoomClean(id, inspected, employee);
    }

    public Reservation getReservation(Long id) {
        return queries.getReservation(id);
    }

    public Guest getGuest(Long id) {
        return guestService.getGuest(id);
    }

    public List<Room> allRooms() {
        return roomService.allRooms();
    }

    public List<Room> activeRooms() {
        return roomService.activeRooms();
    }

    public List<Guest> allGuests() {
        return guestService.allGuests();
    }

    public List<Reservation> allReservations() {
        return queries.allReservations();
    }

    public List<Payment> payments(Long id) {
        return paymentService.payments(id);
    }

    public List<HotelEvent> events() {
        return auditService.events();
    }

    public List<String> outbox() {
        return notificationService.outbox();
    }

    public void clearOutbox() {
        notificationService.clearOutbox();
    }
}
