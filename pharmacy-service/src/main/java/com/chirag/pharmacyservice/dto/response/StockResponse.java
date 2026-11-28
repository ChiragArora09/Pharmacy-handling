package com.chirag.pharmacyservice.dto.response;

import com.chirag.pharmacyservice.entity.PharmacyStock;

import java.time.LocalDateTime;

public record StockResponse(
        String drugKey,
        PharmacyStock.StockStatus stockStatus,
        // Goes up by one on every change. Send it back as expectedVersion.
        Long version,
        LocalDateTime updatedAt
) {}
