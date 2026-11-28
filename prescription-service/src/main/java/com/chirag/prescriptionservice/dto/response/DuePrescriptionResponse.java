package com.chirag.prescriptionservice.dto.response;

import java.time.LocalDate;
import java.util.UUID;

// One row of GET /api/v1/prescriptions/due. Everything refill-scheduler-service needs to write a reminder.
public record DuePrescriptionResponse(
        UUID prescriptionId,
        UUID patientId,
        UUID pharmacyId,
        String rxNumber,
        MedicationResponse medication,
        LocalDate nextRefillDueDate,
        Integer refillsRemaining,
        DueReason reason
) {}
