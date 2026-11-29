package com.chirag.prescriptionservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RenewalDecisionRequest(
        @NotNull
        Decision decision,

        @NotNull @Min(0)
        @Schema(description = "The version you saw. An old one gives 409.", example = "0")
        Long expectedVersion,

        @Size(max = 500)
        @Schema(description = "Needed when declining. Optional when approving.")
        String decisionNote,

        @Size(max = 50)
        @Schema(description = "Needed when approving: the number of the new prescription. It must be new.", example = "RX-2026-0501")
        String newRxNumber,

        @Min(0)
        @Schema(description = "Approving only. Optional: refills on the new prescription. Default: the same as the old one.", example = "3")
        Integer refillsAuthorized,

        @Schema(description = "Approving only. Optional expiration date of the new prescription.", example = "2027-11-30")
        LocalDate expirationDate
) {
    public enum Decision {
        APPROVE, DECLINE
    }
}
