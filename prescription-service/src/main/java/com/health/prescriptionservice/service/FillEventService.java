package com.health.prescriptionservice.service;

import com.health.common.events.FillStatusChangedEvent;
import com.health.prescriptionservice.dto.request.RecordFillRequest;
import com.health.prescriptionservice.entity.ProcessedEvent;
import com.health.prescriptionservice.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

// What the prescription does when pharmacy-service reports a fill (the fill.status-changed topic).
//
//   PENDING             a refill was requested   -> pause reminders (the daily scan skips this prescription)
//   PICKED_UP           the patient collected it -> record the fill (uses a refill, sets the next due date, resumes reminders)
//   FAILED, CANCELLED   the refill ended         -> resume reminders
//   any other status    nothing to do
//
// The event id is saved in processed_events in the same transaction as the change. A repeated event (Kafka delivers
// at least once, and the relay can send twice) finds its id there and does nothing. If the change throws, the id is not
// saved either, because it all rolls back together.
@Service
public class FillEventService {

    public enum Outcome {
        APPLIED, DUPLICATE, IGNORED
    }

    private static final Logger log = LoggerFactory.getLogger(FillEventService.class);

    private final PrescriptionService prescriptions;
    private final ProcessedEventRepository processed;
    private final Clock clock;

    public FillEventService(PrescriptionService prescriptions, ProcessedEventRepository processed, Clock clock) {
        this.prescriptions = prescriptions;
        this.processed = processed;
        this.clock = clock;
    }

    // Throws ResourceNotFoundException (no such prescription) and BusinessRuleViolationException (for example
    // "no refills remaining") when the event cannot be applied. Neither can be fixed by trying again.
    @Transactional
    public Outcome apply(UUID eventId, FillStatusChangedEvent event) {
        if (!changesThePrescription(event.toStatus())) {
            return Outcome.IGNORED;
        }
        if (processed.existsById(eventId)) {
            return Outcome.DUPLICATE;
        }
        switch (event.toStatus()) {
            case "PENDING" -> prescriptions.pauseReminders(event.prescriptionId());
            case "FAILED", "CANCELLED" -> prescriptions.resumeReminders(event.prescriptionId());
            default -> prescriptions.recordFill(event.prescriptionId(), new RecordFillRequest(pickupDate(event)));
        }
        processed.saveAndFlush(ProcessedEvent.builder().eventId(eventId).build());
        log.info("Fill {} is now {}: prescription {} updated", event.fillId(), event.toStatus(), event.prescriptionId());
        return Outcome.APPLIED;
    }

    static boolean changesThePrescription(String toStatus) {
        return "PENDING".equals(toStatus) || "PICKED_UP".equals(toStatus) || "FAILED".equals(toStatus) || "CANCELLED".equals(toStatus);
    }

    // The day of pickup in India, from the time the pharmacy marked it. If the time is missing, today.
    private LocalDate pickupDate(FillStatusChangedEvent event) {
        if (event.changedAt() == null || event.changedAt().isBlank()) {
            return LocalDate.now(clock);
        }
        return Instant.parse(event.changedAt()).atZone(clock.getZone()).toLocalDate();
    }
}
