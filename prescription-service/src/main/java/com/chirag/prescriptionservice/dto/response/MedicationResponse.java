package com.chirag.prescriptionservice.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record MedicationResponse(
        Long medicationId,
        String productCode,
        String name,
        String genericName,
        String strength,
        String form,
        // The JSON name is isControlled (a controlled drug is shown as "Call the pharmacy first" in search).
        @JsonProperty("isControlled") boolean controlled,
        // Built by the database, for example paracetamol:650mg:tablet. Stock and search work on this key.
        String drugKey,
        // Plain-language information for patients. The lists are empty when nothing is written yet.
        String about,
        List<String> uses,
        List<String> howToTake,
        List<String> sideEffects,
        List<String> warnings
) {

    // A medication without information text (for example a newly created one).
    public MedicationResponse(Long medicationId, String productCode, String name, String genericName,
                              String strength, String form, boolean controlled, String drugKey) {
        this(medicationId, productCode, name, genericName, strength, form, controlled, drugKey,
                null, List.of(), List.of(), List.of(), List.of());
    }
}
