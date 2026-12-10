package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.service.HotelManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.view.InternalResourceViewResolver;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;


class HotelControllerTest {

    private HotelManager manager;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {

        manager = mock(HotelManager.class);

        InternalResourceViewResolver viewResolver =
            new InternalResourceViewResolver();

        viewResolver.setPrefix("/WEB-INF/test-views/");
        viewResolver.setSuffix(".jsp");

        mvc = MockMvcBuilders
            .standaloneSetup(
                new ReservationController(manager),
                new RoomController(manager),
                new DashboardController(manager),
                new GuestController(manager),
                new QuoteController(manager),
                new ReportController(manager),
                new MonitoringController(manager)
            )
            .setViewResolvers(viewResolver)
            .build();
    }

    @Test
    void cancelSuccessRedirectsWithMessageAndPassesDto() throws Exception {
        mvc.perform(post("/reservations/5/cancel")
                .param("reason", "changed plans")
                .param("waiveFee", "true")
                .param("refund", "false")
                .param("notifyGuest", "false")
                .param("actor", "frontdesk"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("message", "Reservation cancelled"));

        ArgumentCaptor<CancellationRequest> captor =
                ArgumentCaptor.forClass(CancellationRequest.class);
        verify(manager).cancelReservation(eq(5L), captor.capture(), eq("frontdesk"));
        assertEquals("changed plans", captor.getValue().getReason());
        assertTrue(captor.getValue().isWaiveFee());
        assertFalse(captor.getValue().isRefund());
        assertFalse(captor.getValue().isNotifyGuest());
    }

    @Test
    void cancelFailureRedirectsWithError() throws Exception {
        when(manager.cancelReservation(eq(5L), any(CancellationRequest.class), eq("reception")))
            .thenThrow(new IllegalStateException("Reservation is already cancelled"));

        mvc.perform(post("/reservations/5/cancel").param("reason", "changed plans"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("error", "Reservation is already cancelled"));
    }

    @Test
    void checkInSuccessRedirectsWithMessageAndPassesDto() throws Exception {
        mvc.perform(post("/reservations/5/check-in")
                .param("actualAdults", "1")
                .param("actualChildren", "1")
                .param("documentNumber", "AA12345")
                .param("roomInspected", "true"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("message", "Guest checked in"));

        ArgumentCaptor<CheckInRequest> captor =
                ArgumentCaptor.forClass(CheckInRequest.class);
        verify(manager).checkIn(eq(5L), captor.capture(), eq("reception"));
        assertEquals(1, captor.getValue().getActualAdults());
        assertEquals(1, captor.getValue().getActualChildren());
        assertEquals("AA12345", captor.getValue().getDocumentNumber());
        assertTrue(captor.getValue().isRoomInspected());
        assertTrue(captor.getValue().isSendWelcome());
    }

    @Test
    void checkInFailureRedirectsWithError() throws Exception {
        when(manager.checkIn(eq(5L), any(CheckInRequest.class), eq("reception")))
            .thenThrow(new IllegalStateException("Room must be inspected and clean"));

        mvc.perform(post("/reservations/5/check-in")
                .param("actualAdults", "1")
                .param("documentNumber", "AA12345"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("error", "Room must be inspected and clean"));
    }

    @Test
    void checkOutSuccessRedirectsWithMessageAndPassesDto() throws Exception {
        mvc.perform(post("/reservations/5/check-out")
                .param("paymentReference", "OUT-1")
                .param("minibar", "10.00"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("message", "Guest checked out"));

        ArgumentCaptor<CheckOutRequest> captor =
                ArgumentCaptor.forClass(CheckOutRequest.class);
        verify(manager).checkOut(eq(5L), captor.capture(), eq("reception"));
        assertEquals(new BigDecimal("10.00"), captor.getValue().getMinibar());
        assertEquals(BigDecimal.ZERO, captor.getValue().getDamages());
        assertEquals(BigDecimal.ZERO, captor.getValue().getLateFee());
        assertEquals("CARD", captor.getValue().getPaymentMethod());
        assertEquals("OUT-1", captor.getValue().getPaymentReference());
        assertTrue(captor.getValue().isEmailInvoice());
    }

    @Test
    void checkOutFailureRedirectsWithError() throws Exception {
        when(manager.checkOut(eq(5L), any(CheckOutRequest.class), eq("reception")))
            .thenThrow(new IllegalArgumentException("Charges cannot be negative"));

        mvc.perform(post("/reservations/5/check-out")
                .param("paymentReference", "OUT-1")
                .param("minibar", "-1"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("error", "Charges cannot be negative"));
    }

    @Test
    void paymentSuccessRedirectsWithMessage() throws Exception {
        mvc.perform(post("/reservations/5/payments")
                .param("amount", "50.00")
                .param("method", "CARD")
                .param("reference", "TX-1"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("message", "Payment recorded"));

        verify(manager).recordPayment(5L, new BigDecimal("50.00"),
                "CARD", "TX-1", "reception", true);
    }

    @Test
    void paymentFailureRedirectsWithError() throws Exception {
        when(manager.recordPayment(eq(5L), any(BigDecimal.class),
                eq("CARD"), eq("TX-1"), eq("reception"), eq(true)))
            .thenThrow(new IllegalArgumentException("Payment amount must be positive"));

        mvc.perform(post("/reservations/5/payments")
                .param("amount", "-1")
                .param("method", "CARD")
                .param("reference", "TX-1"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reservations/5"))
            .andExpect(flash().attribute("error", "Payment amount must be positive"));
    }

    @Test
    void cleanSuccessRedirectsHomeWithMessage() throws Exception {
        mvc.perform(post("/rooms/7/clean").param("inspected", "true"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/"))
            .andExpect(flash().attribute("message", "Room marked clean"));

        verify(manager).markRoomClean(7L, true, "housekeeping");
    }

    @Test
    void cleanFailureRedirectsHomeWithError() throws Exception {
        doThrow(new IllegalArgumentException("Room inspection is required"))
            .when(manager).markRoomClean(7L, false, "housekeeping");

        mvc.perform(post("/rooms/7/clean").param("inspected", "false"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/"))
            .andExpect(flash().attribute("error", "Room inspection is required"));
    }

    @Test
    void cancelWithoutReasonReturnsBadRequest() throws Exception {
        mvc.perform(post("/reservations/5/cancel"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(manager);
    }

    @Test
    void checkInWithoutRequiredFieldsReturnsBadRequest() throws Exception {
        mvc.perform(post("/reservations/5/check-in")
                .param("documentNumber", "AA12345"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(manager);
    }

    @Test
    void checkOutWithoutPaymentReferenceReturnsBadRequest() throws Exception {
        mvc.perform(post("/reservations/5/check-out"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(manager);
    }
    
    @Test
    void dashboardLoadsRequiredData() throws Exception {

        when(manager.allReservations())
            .thenReturn(List.of());

        when(manager.allRooms())
            .thenReturn(List.of());

        when(manager.allGuests())
            .thenReturn(List.of());

        mvc.perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(view().name("dashboard"))
            .andExpect(model().attributeExists(
                "reservations",
                "rooms",
                "guests"
            ));

        verify(manager).allReservations();
        verify(manager).allRooms();
        verify(manager).allGuests();
    }
    
    @Test
    void guestControllerLoadsGuestsPage() throws Exception {

        when(manager.allGuests()).thenReturn(List.of());

        mvc.perform(get("/guests"))
            .andExpect(status().isOk())
            .andExpect(view().name("guests"))
            .andExpect(model().attributeExists("guests"));

        verify(manager).allGuests();
    }

    @Test
    void quoteControllerLoadsQuotePage() throws Exception {

        when(manager.activeRooms()).thenReturn(List.of());

        mvc.perform(get("/quote"))
            .andExpect(status().isOk())
            .andExpect(view().name("quote"))
            .andExpect(model().attributeExists("rooms"));

        verify(manager).activeRooms();
        verify(manager, never())
            .quoteReservation(any());
    }

    @Test
    void reportControllerLoadsReportsPage() throws Exception {

        mvc.perform(get("/reports"))
            .andExpect(status().isOk())
            .andExpect(view().name("reports"));
    }

    @Test
    void monitoringControllerLoadsOutboxPage() throws Exception {

        when(manager.outbox()).thenReturn(List.of());

        mvc.perform(get("/outbox"))
            .andExpect(status().isOk())
            .andExpect(view().name("outbox"))
            .andExpect(model().attributeExists("messages"));

        verify(manager).outbox();
    }
}