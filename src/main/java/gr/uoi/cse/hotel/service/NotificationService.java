package gr.uoi.cse.hotel.service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Keeps the existing per-HotelManager in-memory notification outbox. */
public class NotificationService {
    private final List<String> outbox = new CopyOnWriteArrayList<>();

    public void queueRaw(String message) {
        outbox.add(message);
    }

    public List<String> outbox() {
        return List.copyOf(outbox);
    }

    public void clearOutbox() {
        outbox.clear();
    }
}
