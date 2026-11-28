package com.chirag.patientservice.dto.response;

import com.chirag.common.security.Role;

import java.util.UUID;

// What the service reads from the caller's token.
public record MeResponse(
        UUID userId,
        Role role,
        UUID patientId,
        UUID pharmacyId
) {}
