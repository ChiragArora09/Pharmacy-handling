package com.health.refillschedulerservice.client;

import com.health.common.events.EventCodec;
import com.health.common.events.EventEnvelope;
import com.health.common.events.EventTypes;
import com.health.common.events.RefillDueEvent;
import com.health.common.events.Topics;
import com.health.refillschedulerservice.exception.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

// Sends refill.due events. The key is the prescription id, so all events of one prescription stay in order.
// There is no outbox here: a scan is a repeatable job. If Kafka is down the scan says so, and the next scan
// (or an operator's run) sends the same events again.
@Component
public class KafkaRefillDuePublisher implements RefillDuePublisher {

    private final KafkaTemplate<String, String> kafka;
    private final EventCodec codec;
    private final Clock clock;
    private final long sendTimeoutMs;

    public KafkaRefillDuePublisher(KafkaTemplate<String, String> kafka, EventCodec codec, Clock clock,
                                   @Value("${app.events.send-timeout-ms:5000}") long sendTimeoutMs) {
        this.kafka = kafka;
        this.codec = codec;
        this.clock = clock;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    @Override
    public void publish(RefillDueEvent event) {
        String json = codec.toJson(EventEnvelope.of(EventTypes.REFILL_DUE, 0, event, clock));
        try {
            kafka.send(Topics.REFILL_DUE, event.prescriptionId().toString(), json).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Kafka was interrupted while sending the refill-due event");
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            throw new ServiceUnavailableException("Kafka did not take the refill-due event: " + e.getMessage());
        }
    }
}
