package com.chirag.pharmacyservice.outbox;

import com.chirag.pharmacyservice.entity.OutboxEvent;
import com.chirag.pharmacyservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxRelayTest {

    private OutboxEventRepository repo;
    private KafkaTemplate<String, String> kafka;
    private OutboxRelay relay;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        repo = mock(OutboxEventRepository.class);
        kafka = mock(KafkaTemplate.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        relay = new OutboxRelay(repo, kafka, clock, 1000);
    }

    private OutboxEvent row(long id, String key) {
        return OutboxEvent.builder().id(id).eventId(UUID.randomUUID()).topic("fill.status-changed.v1")
                .messageKey(key).payload("{\"n\":" + id + "}").build();
    }

    private CompletableFuture<SendResult<String, String>> ok() {
        return CompletableFuture.completedFuture(null);
    }

    @Test
    void sendsOldestFirst_andMarksEachRowSent() {
        OutboxEvent a = row(1, "rx-1");
        OutboxEvent b = row(2, "rx-1");
        when(repo.findTop50BySentAtIsNullOrderByIdAsc()).thenReturn(List.of(a, b));
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(ok());

        int sent = relay.publishPending();

        assertThat(sent).isEqualTo(2);
        var order = inOrder(kafka);
        order.verify(kafka).send("fill.status-changed.v1", "rx-1", "{\"n\":1}");
        order.verify(kafka).send("fill.status-changed.v1", "rx-1", "{\"n\":2}");
        assertThat(a.getSentAt()).isEqualTo(LocalDateTime.of(2026, 11, 27, 10, 0));
        assertThat(b.getSentAt()).isNotNull();
        verify(repo).save(a);
        verify(repo).save(b);
    }

    @Test
    void whenKafkaIsDown_theFirstFailureStopsTheRound_andNothingIsMarked() {
        OutboxEvent a = row(1, "rx-1");
        OutboxEvent b = row(2, "rx-2");
        when(repo.findTop50BySentAtIsNullOrderByIdAsc()).thenReturn(List.of(a, b));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        assertThat(relay.publishPending()).isZero();

        assertThat(a.getSentAt()).isNull();
        assertThat(b.getSentAt()).isNull();
        verify(repo, never()).save(any());
        verify(kafka, never()).send(eq("fill.status-changed.v1"), eq("rx-2"), anyString());
    }

    @Test
    void aThrownError_isTreatedLikeAFailure_theRoundStopsAndRowsStayWaiting() {
        OutboxEvent a = row(1, "rx-1");
        when(repo.findTop50BySentAtIsNullOrderByIdAsc()).thenReturn(List.of(a));
        when(kafka.send(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("max.block.ms"));

        assertThat(relay.publishPending()).isZero();
        assertThat(a.getSentAt()).isNull();
    }

    @Test
    void anEarlierRowIsKept_whenALaterOneFails() {
        OutboxEvent a = row(1, "rx-1");
        OutboxEvent b = row(2, "rx-2");
        when(repo.findTop50BySentAtIsNullOrderByIdAsc()).thenReturn(List.of(a, b));
        when(kafka.send("fill.status-changed.v1", "rx-1", "{\"n\":1}")).thenReturn(ok());
        when(kafka.send("fill.status-changed.v1", "rx-2", "{\"n\":2}"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("down")));

        assertThat(relay.publishPending()).isEqualTo(1);
        assertThat(a.getSentAt()).isNotNull();
        assertThat(b.getSentAt()).isNull();
    }

    @Test
    void nothingWaiting_sendsNothing() {
        when(repo.findTop50BySentAtIsNullOrderByIdAsc()).thenReturn(List.of());
        assertThat(relay.publishPending()).isZero();
        verify(kafka, never()).send(anyString(), anyString(), anyString());
    }
}
