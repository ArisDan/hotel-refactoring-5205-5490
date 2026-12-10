package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class PricingService {

    private final RoomRepository rooms;

    public PricingService(RoomRepository rooms) {
            this.rooms = rooms;
        }

    public static final class PricingResult {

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

    PricingResult calculateReservationPrice(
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

}
