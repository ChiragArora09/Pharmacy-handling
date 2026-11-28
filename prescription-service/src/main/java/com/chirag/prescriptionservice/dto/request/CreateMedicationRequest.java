package com.chirag.prescriptionservice.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Every field except isControlled is required. A missing or blank one is answered with HTTP 400
// and a message that names the field, for example "genericName: must not be blank".
public record CreateMedicationRequest(

        @NotBlank @Size(max = 20)
        @Schema(description = "Catalogue code of the product. It must be new.", example = "IN-MED-0101")
        String productCode,

        @NotBlank @Size(max = 255)
        @Schema(description = "Name on the package, brand or generic", example = "Crocin 500")
        String name,

        @NotBlank @Size(max = 255)
        @Schema(description = "The drug itself. A brand and a generic product share it.", example = "paracetamol")
        String genericName,

        @NotBlank @Size(max = 50)
        @Schema(example = "500 mg")
        String strength,

        @NotBlank @Size(max = 50)
        @Schema(example = "tablet")
        String form,

        // The JSON name is isControlled. The old name "controlled" is still accepted, so an old request
        // cannot silently turn a controlled drug into a normal one.
        @JsonProperty("isControlled") @JsonAlias("controlled")
        @Schema(description = "Optional. true for a controlled drug (Schedule H1). Empty means false.", example = "false")
        Boolean controlled
) {}
