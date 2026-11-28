package com.chirag.prescriptionservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreatePrescriptionRequest(

        @NotNull
        @Schema(description = "The patient. Get it from GET /api/v1/patients/lookup?email=... in patient-service.", example = "20000000-0000-4000-8000-000000000001")
        UUID patientId,

        @NotNull
        @Schema(description = "From GET /api/v1/medications", example = "1")
        Long medicationId,

        @NotNull
        @Schema(description = "From GET /api/v1/prescribers", example = "1")
        Long prescriberId,

        @NotBlank @Size(max = 50)
        @Schema(description = "Prescription number. It must be new.", example = "RX-2026-0001")
        String rxNumber,

        @NotNull @Positive
        @Schema(description = "Tablets or units in one fill", example = "30")
        BigDecimal quantityPrescribed,

        @NotNull @Positive
        @Schema(description = "Days one fill lasts", example = "30")
        Integer daysSupply,

        @NotNull @Min(0)
        @Schema(description = "Refills after the first fill. 3 refills allow 4 fills in total.", example = "3")
        Integer refillsAuthorized,

        @NotNull
        @Schema(description = "Not in the future", example = "2026-11-01")
        LocalDate writtenDate,

        @Schema(description = "Optional. After this date no new fill can be requested.", example = "2027-11-01")
        LocalDate expirationDate
) {}
