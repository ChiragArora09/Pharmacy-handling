package com.chirag.patientservice.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
        @Schema(example = "Priya")
        @NotBlank @Size(max = 100) String firstName,

        @Schema(example = "Nair")
        @NotBlank @Size(max = 100) String lastName,

        @Schema(example = "1992-03-14", description = "yyyy-MM-dd")
        @NotNull @Past LocalDate dateOfBirth,

        @Schema(example = "priya.nair@demo.test", description = "This is also the login name.")
        @NotBlank @Email @Size(max = 255) String email,

        @Schema(example = "+91 98450 12345", description = "Optional.")
        @Pattern(regexp = ValidationRules.PHONE_REGEX, message = ValidationRules.PHONE_MESSAGE) String phone,

        @Schema(example = "Priya@12345", description = "8 to 72 characters.")
        @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String password
) {}
