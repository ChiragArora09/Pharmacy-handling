package com.chirag.prescriptionservice.dto.response;

import com.chirag.prescriptionservice.entity.Prescription;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PrescriptionResponse(
        UUID prescriptionId,
        UUID patientId,
        UUID pharmacyId,
        MedicationResponse medication,
        PrescriberResponse prescriber,
        String rxNumber,
        BigDecimal quantityPrescribed,
        Integer daysSupply,
        Integer refillsAuthorized,
        Integer refillsRemaining,
        LocalDate lastFilledDate,
        LocalDate nextRefillDueDate,
        // Set while a refill is open at the pharmacy. Reminders are paused until it is cleared.
        LocalDate refillRequestedAt,
        Prescription.Status status,
        LocalDate writtenDate,
        LocalDate expirationDate
) {}
