package com.chirag.patientservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record AddInsuranceRequest(
        @Schema(example = "Star Health and Allied Insurance")
        @NotBlank @Size(max = 150) String insurerName,

        @Schema(example = "P/700012/01/2026/004512")
        @NotBlank @Size(max = 50) String policyNumber,

        @Schema(example = "2026-04-01", description = "The day the policy starts, yyyy-MM-dd.")
        @NotNull LocalDate effectiveDate
) {}
