package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.EventRepository;
import java.util.List;

/** Records and retrieves audit events; event content is kept by each use case. */
public class AuditService {
    private final EventRepository events;

    public AuditService(EventRepository events) {
        this.events = events;
    }

    public void record(HotelEvent event) {
        events.save(event);
    }

    public List<HotelEvent> events() {
        return events.findTop100ByOrderByOccurredAtDesc();
    }
}
