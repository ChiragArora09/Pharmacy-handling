package com.health.pharmacyservice.client;

import java.util.UUID;

// Everything pharmacy-service asks of prescription-service: questions only. When a fill changes, pharmacy-service does not
// call prescription-service any more. It publishes fill.status-changed and prescription-service reacts (Step 5).
//
// Every method throws PrescriptionServiceUnavailableException when prescription-service does not
// answer, and PrescriptionRejectedException when it answers with a refusal.
public interface PrescriptionClient {

    // Can this prescription be filled now? Throws ResourceNotFoundException when it does not exist.
    Eligibility checkEligibility(UUID prescriptionId);

    // Does a medication with this drug key exist in the catalog?
    boolean drugKeyExists(String drugKey);
}
