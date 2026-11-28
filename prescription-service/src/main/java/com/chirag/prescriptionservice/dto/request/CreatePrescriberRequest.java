package com.chirag.prescriptionservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePrescriberRequest(

        @NotBlank @Size(max = 30)
        @Schema(description = "Registration number with the state medical council. It must be new.", example = "GMC/2018/60606")
        String registrationNumber,

        @NotBlank @Size(max = 100)
        @Schema(example = "Neha")
        String firstName,

        @NotBlank @Size(max = 100)
        @Schema(example = "Joshi")
        String lastName,

        @Size(max = 20)
        @Schema(description = "Optional", example = "+91 00000 00207")
        String phone
) {}
