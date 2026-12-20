package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import gr.uoi.cse.hotel.dto.*;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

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

        String firstName = data.getFirstName();
        String lastName = data.getLastName();
        String email = data.getEmail();
        String phone = data.getPhone();
        String country = data.getCountry();
        String documentNumber = data.getDocumentNumber();
        boolean vip = data.isVip();

        validateGuestInput(
            firstName,
            lastName,
            email,
            phone,
            country,
            null
        );

        Guest g = new Guest(
            firstName.trim(),
            lastName.trim(),
            email.trim().toLowerCase(),
            TextSanitizer.clean(phone),
            country.trim(),
            TextSanitizer.clean(documentNumber)
        );

        g.setVip(vip);

        g = guests.save(g);

        audit.recordEvent(
        	    "GUEST",
        	    g.getId(),
        	    "CREATED",
        	    actor,
        	    "email=" + g.getEmail() + ", vip=" + vip,
        	    LocalDateTime.now()
        	);

        if (sendWelcome) {
            notifications.queueMessage(
                g.getEmail(),
                "Welcome",
                "Welcome " + g.getFirstName()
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

        if (firstName == null || firstName.trim().length() < 2)
            errors.add("First name must contain at least 2 characters");

        if (lastName == null || lastName.trim().length() < 2)
            errors.add("Last name must contain at least 2 characters");

        if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
            errors.add("Valid email is required");

        if (email != null) {
            Optional<Guest> existing =
                guests.findByEmailIgnoreCase(email.trim());

            if (existing.isPresent() &&
                    (currentGuestId == null ||
                     !existing.get().getId().equals(currentGuestId))) {

                errors.add("Email already registered");
            }
        }

        if (phone != null && !phone.isBlank() &&
                !phone.matches("[+0-9 ()-]{7,25}"))
            errors.add("Invalid phone");

        if (country == null || country.isBlank())
            errors.add("Country is required");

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

        Guest g = getGuest(id);

        String firstName = data.getFirstName();
        String lastName = data.getLastName();
        String email = data.getEmail();
        String phone = data.getPhone();
        String country = data.getCountry();
        String documentNumber = data.getDocumentNumber();
        boolean vip = data.isVip();

        validateGuestInput(
            firstName,
            lastName,
            email,
            phone,
            country,
            id
        );

        String changes = g.getEmail() + "->" + email;

        g.setFirstName(firstName.trim());
        g.setLastName(lastName.trim());
        g.setEmail(email.trim().toLowerCase());
        g.setPhone(TextSanitizer.clean(phone));
        g.setCountry(country.trim());
        g.setDocumentNumber(TextSanitizer.clean(documentNumber));
        g.setVip(vip);

        guests.save(g);

        audit.recordEvent(
        	    "GUEST",
        	    id,
        	    "UPDATED",
        	    actor,
        	    changes,
        	    LocalDateTime.now()
        	);

        if (sendNotice) {
            notifications.queueMessage(
                g.getEmail(),
                "Profile updated",
                "Your guest profile was updated"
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
