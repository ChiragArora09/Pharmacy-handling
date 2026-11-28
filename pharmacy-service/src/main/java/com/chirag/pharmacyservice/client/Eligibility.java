package com.chirag.pharmacyservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

// What prescription-service answers to "can this prescription be filled now?". Only the fields
// pharmacy-service needs; any other field in the answer is ignored.
@JsonIgnoreProperties(ignoreUnknown = true)
public record Eligibility(
        UUID prescriptionId,
        boolean eligible,
        String reason,
        String message,
        // ORIGINAL or REFILL, only when eligible.
        String fillType,
        UUID patientId,
        UUID pharmacyId,
        MedicationInfo medication
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MedicationInfo(String name, String genericName, String strength, String form) {
    }
}
