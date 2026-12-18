package com.health.pharmacyservice.outbox;

import com.health.common.events.EventCodec;
import com.health.common.events.EventEnvelope;
import com.health.pharmacyservice.entity.OutboxEvent;
import com.health.pharmacyservice.repository.OutboxEventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

// Saves an event in the outbox table. It must run inside the transaction of the change it describes (MANDATORY),
// so the change and its event are saved together or not at all. Nothing is sent to Kafka here.
@Component
public class OutboxWriter {

    private final OutboxEventRepository outbox;
    private final EventCodec codec;
    private final Clock clock;

    public OutboxWriter(OutboxEventRepository outbox, EventCodec codec, Clock clock) {
        this.outbox = outbox;
        this.codec = codec;
        this.clock = clock;
    }

    // aggregateVersion: the version of the fill or stock row after the change.
    @Transactional(propagation = Propagation.MANDATORY)
    public <T> OutboxEvent add(String topic, String eventType, String messageKey, long aggregateVersion, T payload) {
        EventEnvelope<T> event = EventEnvelope.of(eventType, aggregateVersion, payload, clock);
        return outbox.save(OutboxEvent.builder()
                .eventId(event.eventId())
                .topic(topic)
                .messageKey(messageKey)
                .payload(codec.toJson(event))
                .build());
    }
}
