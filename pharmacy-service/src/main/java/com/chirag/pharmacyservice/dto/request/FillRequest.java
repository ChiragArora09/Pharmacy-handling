package com.chirag.pharmacyservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record FillRequest(
        @NotNull
        @Schema(description = "The prescription to fill. Get it from prescription-service.", example = "PRESCRIPTION_ID")
        UUID prescriptionId
) {}
