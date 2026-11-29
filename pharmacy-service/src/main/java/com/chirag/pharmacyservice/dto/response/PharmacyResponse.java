package com.chirag.pharmacyservice.dto.response;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record PharmacyResponse(
        UUID pharmacyId,
        String name,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String pinCode,
        String phone,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean open24Hours,
        // Worked out in the pharmacy's own time zone, from its weekly hours.
        boolean openNow,
        // Only in the "nearby" answer: straight-line distance from the point you gave, in km.
        Double distanceKm,
        // Empty for a 24-hour pharmacy.
        List<Hours> hours
) {
    public record Hours(DayOfWeek day, LocalTime opensAt, LocalTime closesAt) {
    }
}
