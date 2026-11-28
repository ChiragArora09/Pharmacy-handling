package com.chirag.prescriptionservice.dto.response;

import java.util.UUID;

// The answer pharmacy-service gets before it opens a fill. It is always HTTP 200 for a prescription
// that exists: eligible is true or false, and reason and message say why.
public record RefillEligibilityResponse(
        UUID prescriptionId,
        boolean eligible,
        EligibilityReason reason,
        // Plain English, safe to show to the patient.
        String message,
        // Only when eligible: ORIGINAL (the first fill) or REFILL.
        FillType fillType,
        UUID patientId,
        UUID pharmacyId,
        MedicationResponse medication,
        Integer refillsRemaining
) {}
