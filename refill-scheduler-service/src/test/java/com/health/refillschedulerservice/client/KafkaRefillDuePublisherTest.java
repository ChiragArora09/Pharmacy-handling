package com.health.refillschedulerservice.client;

import com.health.common.events.EventCodec;
import com.health.common.events.EventEnvelope;
import com.health.common.events.RefillDueEvent;
import com.health.refillschedulerservice.exception.ServiceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KafkaRefillDuePublisherTest {

    private static final UUID RX = UUID.fromString("30000000-0000-4000-8000-000000000001");

    private KafkaTemplate<String, String> kafka;
    private final EventCodec codec = new EventCodec();
    private KafkaRefillDuePublisher publisher;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        kafka = mock(KafkaTemplate.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T01:30:00Z"), ZoneId.of("Asia/Kolkata"));
        publisher = new KafkaRefillDuePublisher(kafka, codec, clock, 1000);
    }

    private static RefillDueEvent event() {
        return new RefillDueEvent(RX, UUID.randomUUID(), UUID.randomUUID(), "Sai Krupa", "022-26401234", "Dolo 650",
                "REFILL_DUE", "2026-12-06", 2, "2026-12-03");
    }

    @Test
    void sendsTheEnvelopeToTheRefillDueTopic_keyedByThePrescription() {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));
        RefillDueEvent e = event();

        publisher.publish(e);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(org.mockito.ArgumentMatchers.eq("refill.due.v1"), org.mockito.ArgumentMatchers.eq(RX.toString()), json.capture());
        EventEnvelope<RefillDueEvent> back = codec.fromJson(json.getValue(), RefillDueEvent.class);
        assertThat(back.eventType()).isEqualTo("refill.due");
        assertThat(back.occurredAt()).isEqualTo("2026-12-03T01:30:00Z");
        assertThat(back.payload()).isEqualTo(e);
    }

    @Test
    void whenKafkaFails_itIsReportedAsNotAvailable() {
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        assertThatThrownBy(() -> publisher.publish(event()))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("Kafka did not take").hasMessageContaining("broker down");
    }

    @Test
    void aThrownSendError_isReportedTheSameWay() {
        when(kafka.send(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("max.block.ms exceeded"));

        assertThatThrownBy(() -> publisher.publish(event())).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void aSendThatNeverAnswers_timesOut() {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(new CompletableFuture<>());
        KafkaRefillDuePublisher quick = new KafkaRefillDuePublisher(kafka, codec,
                Clock.fixed(Instant.parse("2026-12-03T01:30:00Z"), ZoneId.of("Asia/Kolkata")), 50);

        assertThatThrownBy(() -> quick.publish(event())).isInstanceOf(ServiceUnavailableException.class);
    }
}
