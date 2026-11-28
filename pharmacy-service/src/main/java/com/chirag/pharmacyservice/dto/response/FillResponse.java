package com.chirag.pharmacyservice.dto.response;

import com.chirag.pharmacyservice.entity.FillRecord;

import java.time.LocalDateTime;
import java.util.UUID;

public record FillResponse(
        UUID fillRecordId,
        UUID prescriptionId,
        UUID patientId,
        UUID pharmacyId,
        String pharmacyName,
        String pharmacyPhone,
        String medicationName,
        FillRecord.FillStatus fillStatus,
        LocalDateTime requestedAt,
        LocalDateTime filledAt,
        LocalDateTime pickedUpAt,
        String notes,
        // Send this back as expectedVersion when you change the fill.
        Long version
) {}
