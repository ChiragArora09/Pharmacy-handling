package com.chirag.pharmacyservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

// An event waiting to go to Kafka (Step 5). The change and its event are saved in one
// transaction, so a crash cannot lose an event. A relay publishes the rows and sets sentAt.
@Entity
@Table(name = "outbox_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The same id is inside the payload. Consumers use it to spot repeats.
    @Column(name = "event_id", nullable = false, unique = true, columnDefinition = "CHAR(36)")
    private UUID eventId;

    @Column(name = "topic", nullable = false, length = 100)
    private String topic;

    // Events with the same key stay in order.
    @Column(name = "message_key", nullable = false, length = 500)
    private String messageKey;

    // The whole event as JSON.
    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Null until the relay has published the event.
    @Column(name = "sent_at")
    private LocalDateTime sentAt;
}
