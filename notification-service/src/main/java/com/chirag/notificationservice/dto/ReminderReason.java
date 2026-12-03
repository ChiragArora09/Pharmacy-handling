package com.chirag.notificationservice.dto;

// Why the patient is being reminded. Same meaning as DueReason in prescription-service.
public enum ReminderReason {
    // A refill is left: ask the patient to request it.
    REFILL_DUE,
    // No refill is left: ask the patient to meet the doctor for a new prescription.
    RENEWAL_NEEDED
}
