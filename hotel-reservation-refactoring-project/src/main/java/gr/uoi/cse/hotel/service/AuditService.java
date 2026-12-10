package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.EventRepository;

import java.time.LocalDateTime;
import java.util.List;

public class AuditService {

    private final EventRepository events;

    public AuditService(EventRepository events) {
        this.events = events;
    }

    public void record(HotelEvent event) {
        events.save(event);
    }

    public void recordEvent(
            String entityType,
            Long entityId,
            String action,
            String actor,
            String details,
            LocalDateTime occurredAt) {

        record(new HotelEvent(
            entityType,
            entityId,
            action,
            actor,
            details,
            occurredAt
        ));
    }

    public List<HotelEvent> events() {
        return events.findTop100ByOrderByOccurredAtDesc();
    }
}
