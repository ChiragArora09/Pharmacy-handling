package com.chirag.prescriptionservice.dto.response;

public record PrescriberResponse(
        Long prescriberId,
        String registrationNumber,
        String firstName,
        String lastName,
        String phone
) {}
