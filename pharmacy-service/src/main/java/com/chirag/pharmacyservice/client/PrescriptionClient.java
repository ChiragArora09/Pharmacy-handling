package com.chirag.pharmacyservice.client;

import java.time.LocalDate;
import java.util.UUID;

// Everything pharmacy-service asks of prescription-service. In Step 5 the three "tell" calls
// (pause, resume, record a fill) are replaced by events.
//
// Every method throws PrescriptionServiceUnavailableException when prescription-service does not
// answer, and PrescriptionRejectedException when it answers with a refusal.
public interface PrescriptionClient {

    // Can this prescription be filled now? Throws ResourceNotFoundException when it does not exist.
    Eligibility checkEligibility(UUID prescriptionId);

    // A refill is open: the daily scan must skip this prescription.
    void pauseReminders(UUID prescriptionId);

    // The refill failed: reminders start again.
    void resumeReminders(UUID prescriptionId);

    // The patient picked the medicine up. prescription-service uses one refill (not for the first
    // fill) and sets the next due date to filledDate plus the days supply.
    void recordFill(UUID prescriptionId, LocalDate filledDate);

    // Does a medication with this drug key exist in the catalog?
    boolean drugKeyExists(String drugKey);
}
