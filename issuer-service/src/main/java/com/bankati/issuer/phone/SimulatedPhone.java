package com.bankati.issuer.phone;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Remplace l'envoi de SMS. Les messages restent en mémoire 10 minutes et ne sont écrits
 * ni en base ni dans les logs, car ils contiennent un code en clair.
 */
@Component
public class SimulatedPhone {

    private static final Duration KEPT = Duration.ofMinutes(10);

    private final Map<UUID, List<Sms>> inbox = new ConcurrentHashMap<>();

    public void send(UUID ownerId, String text) {
        inbox.compute(ownerId, (id, messages) -> {
            List<Sms> updated = recent(messages);
            updated.add(new Sms(Instant.now(), text));
            return updated;
        });
    }

    public List<Sms> read(UUID ownerId) {
        List<Sms> messages = recent(inbox.get(ownerId));
        messages.sort(Comparator.comparing(Sms::sentAt).reversed());
        return messages;
    }

    private static List<Sms> recent(List<Sms> messages) {
        List<Sms> kept = new ArrayList<>();
        if (messages != null) {
            messages.stream().filter(m -> m.sentAt().isAfter(Instant.now().minus(KEPT))).forEach(kept::add);
        }
        return kept;
    }

    public record Sms(Instant sentAt, String text) {
        @Override
        public String toString() {
            return "Sms[sentAt=" + sentAt + "]";
        }
    }
}
