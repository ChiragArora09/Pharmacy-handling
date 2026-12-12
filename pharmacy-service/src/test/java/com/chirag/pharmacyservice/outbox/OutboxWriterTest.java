package com.chirag.pharmacyservice.outbox;

import com.chirag.common.events.EventCodec;
import com.chirag.common.events.EventEnvelope;
import com.chirag.common.events.StockUpdatedEvent;
import com.chirag.common.events.Topics;
import com.chirag.pharmacyservice.entity.OutboxEvent;
import com.chirag.pharmacyservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxWriterTest {

    private OutboxEventRepository repo;
    private EventCodec codec;
    private OutboxWriter writer;

    @BeforeEach
    void setUp() {
        repo = mock(OutboxEventRepository.class);
        codec = new EventCodec();
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        writer = new OutboxWriter(repo, codec, clock);
        when(repo.save(any(OutboxEvent.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void savesTheEventAsJson_withItsTopicKeyAndId() {
        UUID pharmacy = UUID.randomUUID();
        StockUpdatedEvent payload = new StockUpdatedEvent(pharmacy, "paracetamol:650mg:tablet", "OUT", "2026-11-27T04:30:00Z");

        OutboxEvent saved = writer.add(Topics.STOCK_UPDATED, "STOCK_UPDATED", pharmacy + "|paracetamol:650mg:tablet", 3, payload);

        ArgumentCaptor<OutboxEvent> row = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repo).save(row.capture());
        assertThat(saved).isSameAs(row.getValue());
        assertThat(row.getValue().getTopic()).isEqualTo("pharmacy.stock-updated.v1");
        assertThat(row.getValue().getMessageKey()).isEqualTo(pharmacy + "|paracetamol:650mg:tablet");
        assertThat(row.getValue().getSentAt()).isNull();

        EventEnvelope<StockUpdatedEvent> back = codec.fromJson(row.getValue().getPayload(), StockUpdatedEvent.class);
        assertThat(back.eventId()).isEqualTo(row.getValue().getEventId());
        assertThat(back.eventType()).isEqualTo("STOCK_UPDATED");
        assertThat(back.aggregateVersion()).isEqualTo(3);
        assertThat(back.payload()).isEqualTo(payload);
    }

    @Test
    void mustRunInsideTheCallersTransaction() throws Exception {
        Method add = OutboxWriter.class.getMethod("add", String.class, String.class, String.class, long.class, Object.class);
        assertThat(add.getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.MANDATORY);
    }
}
