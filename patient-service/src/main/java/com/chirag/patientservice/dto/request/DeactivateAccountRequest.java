package com.chirag.patientservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record DeactivateAccountRequest(
        @Schema(example = "Priya@12345", description = "Your password, to confirm it is you.")
        @NotBlank String password
) {}
