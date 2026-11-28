package com.chirag.prescriptionservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

// The whole body is optional, and so is filledDate: an empty body or {} means "filled today".
// Kept as its own type rather than a bare LocalDate so the endpoint can get more fields later
// without breaking the API.
public record RecordFillRequest(

        @Schema(description = "The day the pharmacy filled it. Not in the future, not before the written date. Leave it out for today.",
                example = "2026-11-23")
        LocalDate filledDate
) {}
