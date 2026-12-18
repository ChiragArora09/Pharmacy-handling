package com.health.patientservice.dto.response;

import java.time.LocalDate;

public record InsuranceResponse(
        Long planId,
        String insurerName,
        String policyNumber,
        LocalDate effectiveDate
) {}
