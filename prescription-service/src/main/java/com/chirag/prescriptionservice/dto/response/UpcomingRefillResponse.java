package com.chirag.prescriptionservice.dto.response;

import java.time.LocalDate;
import java.util.UUID;

// One card on the patient's dashboard: a prescription that needs attention soon.
public record UpcomingRefillResponse(
        UUID prescriptionId,
        String rxNumber,
        UUID pharmacyId,
        MedicationResponse medication,
        // Null while the first fill has not been done.
        LocalDate nextRefillDueDate,
        // Days from today to the due date. Negative means overdue. Null while the first fill has not been done.
        Integer daysLeft,
        Integer refillsRemaining,
        State state,
        // True while a refill is open at the pharmacy (reminders are paused).
        boolean refillOpen,
        // Whether a refill (or the first fill) can be requested right now, and the words to show if it cannot.
        boolean canRequestRefill,
        String message
) {
    public enum State {
        OVERDUE, DUE_SOON, UPCOMING, AWAITING_FIRST_FILL
    }
}
