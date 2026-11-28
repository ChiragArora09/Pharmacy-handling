package com.chirag.patientservice.dto.response;

import java.time.LocalDate;
import java.util.UUID;

public record PatientResponse(
        UUID patientId,
        String firstName,
        String lastName,
        LocalDate dateOfBirth,
        String email,
        String phone,
        UUID preferredPharmacyId
) {}
