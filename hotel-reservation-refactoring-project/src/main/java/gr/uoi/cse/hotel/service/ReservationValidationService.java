package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class ReservationValidationService {

    private final ReservationRepository reservations;

    public ReservationValidationService(ReservationRepository reservations) {
            this.reservations = reservations;
        }

    void validateReservationInput(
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

    void validateRoomAvailability(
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

    void validateUpdateInput(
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

}
