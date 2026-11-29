package com.chirag.prescriptionservice.dto.response;

import com.chirag.prescriptionservice.entity.RenewalRequest;

import java.time.LocalDateTime;
import java.util.UUID;

public record RenewalResponse(
        UUID renewalId,
        UUID prescriptionId,
        // The number and medicine of the prescription being renewed.
        String rxNumber,
        String medicationName,
        UUID patientId,
        UUID pharmacyId,
        RenewalRequest.Status status,
        String patientNote,
        String decisionNote,
        // The prescription written when the request was approved.
        UUID newPrescriptionId,
        LocalDateTime requestedAt,
        LocalDateTime decidedAt,
        Long version
) {}
