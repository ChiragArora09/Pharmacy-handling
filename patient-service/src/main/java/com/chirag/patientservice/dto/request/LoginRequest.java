package com.chirag.patientservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Schema(example = "priya.nair@demo.test")
        @NotBlank @Size(max = 255) String email,

        @Schema(example = "Priya@12345")
        @NotBlank @Size(max = 100) String password
) {}
