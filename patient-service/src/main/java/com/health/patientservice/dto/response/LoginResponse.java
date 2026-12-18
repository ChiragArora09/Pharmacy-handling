package com.health.patientservice.dto.response;

import com.health.common.security.Role;

import java.util.UUID;

// patientId is set for a PATIENT login and pharmacyId for a PHARMACY login. An ADMIN login has neither.
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UUID userId,
        Role role,
        UUID patientId,
        UUID pharmacyId
) {}
