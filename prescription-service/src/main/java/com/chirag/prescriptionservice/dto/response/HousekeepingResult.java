package com.chirag.prescriptionservice.dto.response;

// What the daily job did: how many prescriptions it closed, and how.
public record HousekeepingResult(
        int expired,
        int completed
) {}
