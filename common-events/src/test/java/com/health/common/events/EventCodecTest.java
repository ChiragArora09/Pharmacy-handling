package com.health.common.events;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventCodecTest {

    private final EventCodec codec = new EventCodec();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-03T04:30:00Z"), ZoneId.of("Asia/Kolkata"));

    private static FillStatusChangedEvent fill() {
        return new FillStatusChangedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Sai Krupa", "022-26401234", "Dolo 650", "PENDING", "IN_PROGRESS", "note", "2026-12-03T04:30:00Z");
    }

    @Test
    void anEvent_survivesTheRoundTrip() {
        FillStatusChangedEvent payload = fill();
        EventEnvelope<FillStatusChangedEvent> sent = EventEnvelope.of(EventTypes.FILL_STATUS_CHANGED, 7, payload, clock);

        EventEnvelope<FillStatusChangedEvent> back = codec.fromJson(codec.toJson(sent), FillStatusChangedEvent.class);

        assertThat(back).isEqualTo(sent);
        assertThat(back.eventType()).isEqualTo("fill.status-changed");
        assertThat(back.eventVersion()).isEqualTo(1);
        assertThat(back.occurredAt()).isEqualTo("2026-12-03T04:30:00Z");
        assertThat(back.aggregateVersion()).isEqualTo(7);
    }

    @Test
    void everyEventGetsItsOwnId() {
        FillStatusChangedEvent payload = fill();
        assertThat(EventEnvelope.of("x", 0, payload, clock).eventId()).isNotEqualTo(EventEnvelope.of("x", 0, payload, clock).eventId());
    }

    @Test
    void theCorrelationIdFollowsTheRequest_orIsMadeUp() {
        MDC.put(Correlation.MDC_KEY, "req-123");
        try {
            assertThat(EventEnvelope.of("x", 0, fill(), clock).correlationId()).isEqualTo("req-123");
        } finally {
            MDC.remove(Correlation.MDC_KEY);
        }
        assertThat(EventEnvelope.of("x", 0, fill(), clock).correlationId()).isNotBlank();
    }

    @Test
    void readingAnEventPutsItsCorrelationIdInTheLogContext() {
        MDC.put(Correlation.MDC_KEY, "req-12345");
        String json = codec.toJson(EventEnvelope.of("x", 0, fill(), clock));
        MDC.remove(Correlation.MDC_KEY);
        try {
            codec.fromJson(json, FillStatusChangedEvent.class);
            assertThat(MDC.get(Correlation.MDC_KEY)).isEqualTo("req-12345");
        } finally {
            MDC.remove(Correlation.MDC_KEY);
        }
    }

    @Test
    void anUnsafeCorrelationIdIsNotPutInTheLogContext_andTheOldOneIsForgotten() {
        MDC.put(Correlation.MDC_KEY, "req-12345");
        String json = codec.toJson(EventEnvelope.of("x", 0, fill(), clock)).replace("req-12345", "bad\\nINFO fake line");
        try {
            MDC.put(Correlation.MDC_KEY, "previous-event-id");
            codec.fromJson(json, FillStatusChangedEvent.class);
            assertThat(MDC.get(Correlation.MDC_KEY)).isNull();
        } finally {
            MDC.remove(Correlation.MDC_KEY);
        }
    }

    @Test
    void aNewerProducerMayAddAField() {
        String json = codec.toJson(EventEnvelope.of("x", 0, fill(), clock)).replace("\"payload\":{", "\"payload\":{\"brandNew\":\"field\",");
        assertThat(codec.fromJson(json, FillStatusChangedEvent.class).payload().toStatus()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void textThatIsNotAnEvent_isNotRetryable() {
        for (String bad : new String[]{null, "", "   ", "not json", "[1,2]", "{}", "{\"eventId\":\"" + UUID.randomUUID() + "\"}"}) {
            assertThatThrownBy(() -> codec.fromJson(bad, FillStatusChangedEvent.class))
                    .isInstanceOf(NonRetryableEventException.class);
        }
    }

    @Test
    void theDeadLetterTopicIsNamedAfterTheTopic() {
        assertThat(Topics.deadLetterOf(Topics.REFILL_DUE)).isEqualTo("refill.due.v1.DLT");
        assertThat(Topics.deadLetterOf(Topics.FILL_STATUS_CHANGED)).isEqualTo("fill.status-changed.v1.DLT");
    }

    @Test
    void aPharmacyUpdate_survivesTheRoundTrip() {
        PharmacyUpdatedEvent payload = new PharmacyUpdatedEvent(UUID.randomUUID(), "Sai Krupa Medicals", "12 Linking Road", "Bandra West",
                "Mumbai", "Maharashtra", "400050", "022-26401234", 19.0596, 72.8295, "Asia/Kolkata", false, true,
                List.of(new PharmacyUpdatedEvent.Hours("MONDAY", "09:00", "21:00")));
        EventEnvelope<PharmacyUpdatedEvent> sent = EventEnvelope.of(EventTypes.PHARMACY_UPDATED, 1767000000000L, payload, clock);

        EventEnvelope<PharmacyUpdatedEvent> back = codec.fromJson(codec.toJson(sent), PharmacyUpdatedEvent.class);

        assertThat(back).isEqualTo(sent);
        assertThat(back.payload().hours()).hasSize(1);
    }
}
