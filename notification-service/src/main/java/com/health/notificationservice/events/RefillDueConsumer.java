package com.health.notificationservice.events;

import com.health.common.events.EventCodec;
import com.health.common.events.EventEnvelope;
import com.health.common.events.NonRetryableEventException;
import com.health.common.events.RefillDueEvent;
import com.health.common.events.Topics;
import com.health.notificationservice.dto.ReminderReason;
import com.health.notificationservice.dto.ReminderRequest;
import com.health.notificationservice.dto.ReminderResult;
import com.health.notificationservice.exception.ResourceNotFoundException;
import com.health.notificationservice.service.ReminderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

// Reads refill.due events from the scheduler and sends the reminder.
//
//   Bad event (not JSON, no such reason, bad date) or no such patient: NonRetryableEventException. The error handler
//                    sends it to refill.due.v1.DLT at once. Retrying cannot fix it.
//   patient-service down: the exception goes up, the handler waits and tries again (app.events.retries), then the DLT.
//   Same event twice: ReminderService's dedupe key sends nothing the second time.
//   Mail server down: the log row is FAILED; tomorrow's scan publishes the event again and the reminder is retried then.
@Component
public class RefillDueConsumer {

    private static final Logger log = LoggerFactory.getLogger(RefillDueConsumer.class);

    private final ReminderService reminders;
    private final EventCodec codec;

    public RefillDueConsumer(ReminderService reminders, EventCodec codec) {
        this.reminders = reminders;
        this.codec = codec;
    }

    @KafkaListener(topics = Topics.REFILL_DUE, groupId = "notification-service")
    public void onMessage(String json) {
        handle(json);
    }

    // Separate from the listener method so tests can call it directly.
    ReminderResult handle(String json) {
        EventEnvelope<RefillDueEvent> event = codec.fromJson(json, RefillDueEvent.class);
        RefillDueEvent due = event.payload();
        ReminderRequest request;
        try {
            if (due.patientId() == null || due.prescriptionId() == null || due.medicationName() == null || due.dueDate() == null) {
                throw new NonRetryableEventException("The refill-due event is missing a required field");
            }
            request = new ReminderRequest(due.patientId(), due.prescriptionId(), ReminderReason.valueOf(due.reason()),
                    LocalDate.parse(due.dueDate()), due.medicationName(), due.pharmacyName(), due.pharmacyPhone(),
                    due.scanDate() == null ? null : LocalDate.parse(due.scanDate()));
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new NonRetryableEventException("The refill-due event has a value that cannot be read: " + e.getMessage(), e);
        }
        try {
            ReminderResult result = reminders.remind(request);
            log.info("refill.due for prescription {}: {}", due.prescriptionId(), result);
            return result;
        } catch (ResourceNotFoundException e) {
            throw new NonRetryableEventException(e.getMessage(), e);
        }
    }
}
