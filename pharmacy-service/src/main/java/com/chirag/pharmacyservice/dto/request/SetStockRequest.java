package com.chirag.pharmacyservice.dto.request;

import com.chirag.pharmacyservice.entity.PharmacyStock;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SetStockRequest(
        @NotBlank @Size(max = 400)
        @Schema(description = "From prescription-service: the drugKey of a medication (generic name, strength and form).", example = "paracetamol:650mg:tablet")
        String drugKey,

        @NotNull
        @Schema(description = "IN_STOCK, LOW or OUT", example = "LOW")
        PharmacyStock.StockStatus stockStatus,

        @Schema(description = "Leave it out the first time you set this drug. After that it is required: the version you saw. "
                + "A different number means someone changed it since, and you get 409.", example = "0")
        Long expectedVersion
) {}
