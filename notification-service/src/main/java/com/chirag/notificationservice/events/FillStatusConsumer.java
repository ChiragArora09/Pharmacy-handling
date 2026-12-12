package com.chirag.notificationservice.events;

import com.chirag.common.events.EventCodec;
import com.chirag.common.events.EventEnvelope;
import com.chirag.common.events.FillStatusChangedEvent;
import com.chirag.common.events.NonRetryableEventException;
import com.chirag.common.events.Topics;
import com.chirag.notificationservice.exception.ResourceNotFoundException;
import com.chirag.notificationservice.service.FillMessageService;
import com.chirag.notificationservice.service.FillMessageService.Outcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Reads fill.status-changed events from pharmacy-service and tells the patient when a refill is ready or has a problem.
// The prescription-service reads the same topic with its own group, so each service gets every event.
@Component
public class FillStatusConsumer {

    private static final Logger log = LoggerFactory.getLogger(FillStatusConsumer.class);

    private final FillMessageService messages;
    private final EventCodec codec;

    public FillStatusConsumer(FillMessageService messages, EventCodec codec) {
        this.messages = messages;
        this.codec = codec;
    }

    @KafkaListener(topics = Topics.FILL_STATUS_CHANGED, groupId = "notification-service")
    public void onMessage(String json) {
        handle(json);
    }

    Outcome handle(String json) {
        EventEnvelope<FillStatusChangedEvent> event = codec.fromJson(json, FillStatusChangedEvent.class);
        FillStatusChangedEvent fill = event.payload();
        if (fill.patientId() == null || fill.fillId() == null || fill.prescriptionId() == null) {
            throw new NonRetryableEventException("The fill event is missing a required field");
        }
        try {
            Outcome outcome = messages.onFillChanged(fill);
            log.info("fill.status-changed {} -> {} for fill {}: {}", fill.fromStatus(), fill.toStatus(), fill.fillId(), outcome);
            return outcome;
        } catch (ResourceNotFoundException e) {
            throw new NonRetryableEventException(e.getMessage(), e);
        }
    }
}
