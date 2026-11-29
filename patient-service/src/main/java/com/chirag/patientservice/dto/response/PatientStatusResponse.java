package com.chirag.patientservice.dto.response;

import java.util.UUID;

// What other services need to know before they use a patient id: it exists, and the account is not switched off.
public record PatientStatusResponse(
        UUID patientId,
        boolean active
) {}
