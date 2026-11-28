package com.chirag.pharmacyservice.dto.request;

import com.chirag.pharmacyservice.entity.FillRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StatusChangeRequest(
        @NotNull
        @Schema(description = "The status to move to. Allowed moves: PENDING to IN_PROGRESS, OUT_OF_STOCK or FAILED; "
                + "IN_PROGRESS to READY_FOR_PICKUP, OUT_OF_STOCK or FAILED; READY_FOR_PICKUP to PICKED_UP or FAILED; "
                + "OUT_OF_STOCK to IN_PROGRESS or FAILED.", example = "IN_PROGRESS")
        FillRecord.FillStatus toStatus,

        @NotNull
        @Schema(description = "The version you saw when you read the fill. A different number means someone changed it since, and you get 409.", example = "0")
        Long expectedVersion,

        @Size(max = 500)
        @Schema(description = "Optional note, kept in the history.", example = "Strip of 10 tablets short, waiting for stock")
        String note
) {}
