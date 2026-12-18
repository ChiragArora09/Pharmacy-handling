package com.health.common.events;

import java.util.List;
import java.util.UUID;

// Payload of pharmacy.updated. Everything a search needs to know about one pharmacy, in one message:
// where it is, how to call it, when it is open. Published by pharmacy-service, read by availability-service.
// The envelope's aggregateVersion is the time of publishing in milliseconds, so a later event always has a bigger number.
// Dates and times are text. Hours are in the pharmacy's own time zone ("09:00", "21:30").
public record PharmacyUpdatedEvent(
        UUID pharmacyId,
        String name,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String pinCode,
        String phone,
        double latitude,
        double longitude,
        // IANA name such as "Asia/Kolkata".
        String timeZone,
        // A 24-hour pharmacy has no rows in hours.
        boolean open24Hours,
        // An inactive pharmacy is never shown in search.
        boolean active,
        List<Hours> hours
) {

    // day is the English name in capitals ("MONDAY"). A day with no entry means closed that day.
    public record Hours(String day, String opensAt, String closesAt) {
    }
}
