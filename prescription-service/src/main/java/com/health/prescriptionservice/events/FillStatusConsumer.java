package com.health.prescriptionservice.events;

import com.health.common.events.EventCodec;
import com.health.common.events.EventEnvelope;
import com.health.common.events.FillStatusChangedEvent;
import com.health.common.events.NonRetryableEventException;
import com.health.common.events.Topics;
import com.health.prescriptionservice.exception.BusinessRuleViolationException;
import com.health.prescriptionservice.exception.ResourceNotFoundException;
import com.health.prescriptionservice.service.FillEventService;
import com.health.prescriptionservice.service.FillEventService.Outcome;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeParseException;

// Reads fill.status-changed events and lets FillEventService update the prescription.
//
//   Broken event, unknown prescription, or a rule that refuses it (no refills left): NonRetryableEventException.
//       The event goes to fill.status-changed.v1.DLT at once and the next event is read.
//   Database trouble: the exception goes up, the handler waits and tries again (app.events.retries), then the DLT.
@Component
public class FillStatusConsumer {

    private final FillEventService fillEvents;
    private final EventCodec codec;

    public FillStatusConsumer(FillEventService fillEvents, EventCodec codec) {
        this.fillEvents = fillEvents;
        this.codec = codec;
    }

    @KafkaListener(topics = Topics.FILL_STATUS_CHANGED, groupId = "prescription-service")
    public void onMessage(String json) {
        handle(json);
    }

    Outcome handle(String json) {
        EventEnvelope<FillStatusChangedEvent> event = codec.fromJson(json, FillStatusChangedEvent.class);
        FillStatusChangedEvent fill = event.payload();
        if (fill.prescriptionId() == null || fill.toStatus() == null) {
            throw new NonRetryableEventException("The fill event has no prescription or no status");
        }
        try {
            return fillEvents.apply(event.eventId(), fill);
        } catch (ResourceNotFoundException | BusinessRuleViolationException | DateTimeParseException e) {
            throw new NonRetryableEventException("The fill event cannot be applied: " + e.getMessage(), e);
        }
    }
}
