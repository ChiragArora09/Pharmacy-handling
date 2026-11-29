package com.chirag.prescriptionservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateRenewalRequest(
        @NotNull
        @Schema(description = "The prescription that has no refills left or has expired.", example = "b0000000-0000-4000-8000-000000000001")
        UUID prescriptionId,

        @Size(max = 500)
        @Schema(description = "Optional. For example: I still need this medicine every day.")
        String note
) {}
