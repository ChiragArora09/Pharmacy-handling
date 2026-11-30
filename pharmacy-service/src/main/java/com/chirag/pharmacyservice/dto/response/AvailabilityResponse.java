package com.chirag.pharmacyservice.dto.response;

import com.chirag.pharmacyservice.entity.PharmacyStock.StockStatus;

import java.time.LocalDateTime;

// One pharmacy that says it has the medicine, with how far it is and when it last confirmed.
public record AvailabilityResponse(
        PharmacyResponse pharmacy,
        // IN_STOCK or LOW. A pharmacy that says OUT, or never said anything, is not listed.
        StockStatus stockStatus,
        // When the pharmacy last confirmed this status.
        LocalDateTime lastConfirmed
) {}
