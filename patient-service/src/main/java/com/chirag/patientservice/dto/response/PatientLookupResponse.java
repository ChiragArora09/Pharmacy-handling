package com.chirag.patientservice.dto.response;

import java.util.UUID;

// What a pharmacy gets back from the lookup by email: just enough to write a prescription for the right person.
public record PatientLookupResponse(
        UUID patientId,
        String firstName,
        String lastName
) {}
