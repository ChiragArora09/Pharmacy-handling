package com.chirag.patientservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdatePreferenceRequest(
        @Schema(example = "true", description = "Send reminders on this channel?")
        @NotNull Boolean enabled,

        @Schema(example = "3", description = "How many days before the refill is due. 1 to 7.")
        @NotNull
        @Min(value = 1, message = "must be between 1 and 7")
        @Max(value = 7, message = "must be between 1 and 7") Integer reminderDaysBefore
) {}
