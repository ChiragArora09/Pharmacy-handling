package com.health.pharmacyservice.outbox;

import com.health.pharmacyservice.entity.OutboxEvent;
import com.health.pharmacyservice.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

// Publishes the outbox rows to Kafka, oldest first, and marks each one sent.
//
//   Kafka is down.   The first failed row stops the round (so the order is kept). The rows stay in MySQL and the next
//                    round, a second later, tries again. Nothing is lost and the pharmacy's change was already saved.
//   Crash.           If the service stops after Kafka took an event but before the row is marked sent, the event is sent
//                    again after the restart. Consumers skip a repeat by its event id.
//
// Not transactional on purpose: each row is marked in its own save, right after Kafka confirmed it.
// Run one copy of this service. Two copies would both send the same rows (harmless, but wasteful).
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;
    private final long sendTimeoutMs;

    public OutboxRelay(OutboxEventRepository outbox, KafkaTemplate<String, String> kafka, Clock clock,
                       @Value("${app.outbox.send-timeout-ms:5000}") long sendTimeoutMs) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.clock = clock;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    @Scheduled(fixedDelayString = "${app.outbox.relay-interval-ms:1000}")
    public void run() {
        int sent = publishPending();
        if (sent > 0) {
            log.info("Outbox: {} event(s) published to Kafka", sent);
        }
    }

    // One round. Returns how many events were published.
    public int publishPending() {
        List<OutboxEvent> batch = outbox.findTop50BySentAtIsNullOrderByIdAsc();
        int sent = 0;
        for (OutboxEvent event : batch) {
            try {
                kafka.send(event.getTopic(), event.getMessageKey(), event.getPayload()).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return sent;
            } catch (ExecutionException | TimeoutException | RuntimeException e) {
                log.warn("Outbox: Kafka did not take event {} ({} waiting). Trying again soon. {}",
                        event.getEventId(), batch.size() - sent, e.getMessage());
                return sent;
            }
            event.setSentAt(LocalDateTime.now(clock));
            outbox.save(event);
            sent++;
        }
        return sent;
    }
}
