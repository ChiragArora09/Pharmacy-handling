package com.chirag.patientservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

// The email and the date of birth cannot be changed here. The email is the login name.
public record UpdatePatientRequest(
        @Schema(example = "Priya")
        @NotBlank @Size(max = 100) String firstName,

        @Schema(example = "Nair")
        @NotBlank @Size(max = 100) String lastName,

        @Schema(example = "+91 98450 12345", description = "Leave it out to remove the phone number.")
        @Pattern(regexp = ValidationRules.PHONE_REGEX, message = ValidationRules.PHONE_MESSAGE) String phone,

        @Schema(example = "10000000-0000-4000-8000-000000000001",
                description = "The patient's usual pharmacy (an id from pharmacy-service). Leave it out for none.")
        UUID preferredPharmacyId
) {}
