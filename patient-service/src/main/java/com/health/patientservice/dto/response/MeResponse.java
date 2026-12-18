package com.health.patientservice.dto.response;

import com.health.common.security.Role;

import java.util.UUID;

// What the service reads from the caller's token.
public record MeResponse(
        UUID userId,
        Role role,
        UUID patientId,
        UUID pharmacyId
) {}
