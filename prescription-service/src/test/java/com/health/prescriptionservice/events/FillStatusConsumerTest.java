package com.health.prescriptionservice.events;

import com.health.common.events.EventCodec;
import com.health.common.events.EventEnvelope;
import com.health.common.events.FillStatusChangedEvent;
import com.health.common.events.NonRetryableEventException;
import com.health.prescriptionservice.exception.BusinessRuleViolationException;
import com.health.prescriptionservice.exception.ResourceNotFoundException;
import com.health.prescriptionservice.service.FillEventService;
import com.health.prescriptionservice.service.FillEventService.Outcome;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class FillStatusConsumerTest {

    private static final UUID RX = UUID.fromString("b0000000-0000-4000-8000-000000000001");

    private final EventCodec codec = new EventCodec();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-03T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
    private final FillEventService fillEvents = mock(FillEventService.class);
    private final FillStatusConsumer consumer = new FillStatusConsumer(fillEvents, codec);

    private EventEnvelope<FillStatusChangedEvent> envelope(UUID rx, String to) {
        return EventEnvelope.of("fill.status-changed", 2, new FillStatusChangedEvent(UUID.randomUUID(), rx, UUID.randomUUID(),
                UUID.randomUUID(), "Sai Krupa", "022-26401234", "Dolo 650", "READY_FOR_PICKUP", to, null, "2026-12-03T04:30:00Z"), clock);
    }

    @Test
    void passesTheEventIdAndPayloadOn() {
        EventEnvelope<FillStatusChangedEvent> sent = envelope(RX, "PICKED_UP");
        when(fillEvents.apply(any(), any())).thenReturn(Outcome.APPLIED);

        assertThat(consumer.handle(codec.toJson(sent))).isEqualTo(Outcome.APPLIED);

        ArgumentCaptor<FillStatusChangedEvent> payload = ArgumentCaptor.forClass(FillStatusChangedEvent.class);
        verify(fillEvents).apply(org.mockito.ArgumentMatchers.eq(sent.eventId()), payload.capture());
        assertThat(payload.getValue().toStatus()).isEqualTo("PICKED_UP");
        assertThat(payload.getValue().prescriptionId()).isEqualTo(RX);
    }

    @Test
    void aBrokenEvent_isNotRetried() {
        assertThatThrownBy(() -> consumer.handle("nonsense")).isInstanceOf(NonRetryableEventException.class);
        assertThatThrownBy(() -> consumer.handle(codec.toJson(envelope(null, "PENDING")))).isInstanceOf(NonRetryableEventException.class);
        assertThatThrownBy(() -> consumer.handle(codec.toJson(envelope(RX, null)))).isInstanceOf(NonRetryableEventException.class);
        verifyNoMoreInteractions(fillEvents);
    }

    @Test
    void anEventThatTheRulesRefuse_isNotRetried() {
        doThrow(new BusinessRuleViolationException("No refills remaining")).when(fillEvents).apply(any(), any());
        assertThatThrownBy(() -> consumer.handle(codec.toJson(envelope(RX, "PICKED_UP"))))
                .isInstanceOf(NonRetryableEventException.class).hasMessageContaining("No refills remaining");

        doThrow(new ResourceNotFoundException("Prescription not found")).when(fillEvents).apply(any(), any());
        assertThatThrownBy(() -> consumer.handle(codec.toJson(envelope(RX, "PENDING")))).isInstanceOf(NonRetryableEventException.class);
    }

    @Test
    void aDatabaseError_goesUpUnchanged_soTheEventIsRetried() {
        doThrow(new IllegalStateException("db down")).when(fillEvents).apply(any(), any());
        assertThatThrownBy(() -> consumer.handle(codec.toJson(envelope(RX, "PENDING")))).isInstanceOf(IllegalStateException.class);
    }
}
