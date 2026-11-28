package com.chirag.prescriptionservice.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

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
        String drugKey
) {}
