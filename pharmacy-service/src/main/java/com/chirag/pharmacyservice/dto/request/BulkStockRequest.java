package com.chirag.pharmacyservice.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BulkStockRequest(
        @NotEmpty @Size(max = 50) @Valid
        List<SetStockRequest> items
) {}
