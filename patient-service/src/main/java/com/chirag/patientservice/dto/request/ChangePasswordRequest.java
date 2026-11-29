package com.chirag.patientservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @Schema(example = "Priya@12345")
        @NotBlank String currentPassword,

        @Schema(example = "Priya@67890", description = "8 to 72 characters, and different from the current one.")
        @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String newPassword
) {}
