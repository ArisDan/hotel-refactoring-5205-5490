package gr.uoi.cse.hotel.service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class NotificationService {

    private final List<String> outbox =
            new CopyOnWriteArrayList<>();

    public void queueMessage(
            String recipient,
            String subject,
            String body) {

        queueRaw(
            "TO=" + recipient
            + "|SUBJECT=" + subject
            + "|BODY=" + body
        );
    }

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