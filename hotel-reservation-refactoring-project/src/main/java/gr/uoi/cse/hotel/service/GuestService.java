package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Extracted from HotelManager for RF-12 (Large Class). */
public class GuestService {

    private final GuestRepository guests;
    private final NotificationService notifications;
    private final AuditService audit;

    public GuestService(GuestRepository guests,
             NotificationService notifications, AuditService audit) {
            this.guests = guests;
            this.notifications = notifications;
            this.audit = audit;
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
            TextSanitizer.clean(phone),
            country.trim(),
            TextSanitizer.clean(documentNumber)
        );

        g.setVip(vip);

        // Save guest
        g = guests.save(g);

        // Record audit event
        audit.record(new HotelEvent(
            "GUEST",
            g.getId(),
            "CREATED",
            actor,
            "email=" + g.getEmail() + ", vip=" + vip,
            LocalDateTime.now()
        ));

        // Queue welcome notification
        if (sendWelcome) {
            notifications.queueRaw(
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
        g.setPhone(TextSanitizer.clean(phone));
        g.setCountry(country.trim());
        g.setDocumentNumber(TextSanitizer.clean(documentNumber));
        g.setVip(vip);

        // Save changes
        guests.save(g);

        // Record audit event
        audit.record(new HotelEvent(
            "GUEST",
            id,
            "UPDATED",
            actor,
            changes,
            LocalDateTime.now()
        ));

        // Queue profile update notification
        if (sendNotice) {
            notifications.queueRaw(
                "TO=" + g.getEmail()
                + "|SUBJECT=Profile updated"
                + "|BODY=Your guest profile was updated"
            );
        }

        return g;
    }

    public Guest getGuest(Long id) {
    	return guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));

    }

    public List<Guest> allGuests() {
    	return guests.findAllByOrderByLastNameAscFirstNameAsc();

    }

}
