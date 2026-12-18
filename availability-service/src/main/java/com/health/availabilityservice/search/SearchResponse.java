package com.health.availabilityservice.search;

import java.util.List;
import java.util.UUID;

// The answer to one search.
//
//   indexStatus   READY, or REBUILDING while the index is being rebuilt from Kafka. A short or empty list while
//                 REBUILDING does not mean nobody has the medicine.
//   results       up to 20 pharmacies, nearest first.
public record SearchResponse(String indexStatus, double radiusKm, int count, List<Result> results) {

    // availability is IN_STOCK, LOW, or UNCONFIRMED (the pharmacy has not confirmed within the freshness limit).
    // lastConfirmed is when the pharmacy last set the status, in UTC. todayHours is text for people, in the pharmacy's own time.
    public record Result(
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
            double distanceKm,
            boolean open24Hours,
            boolean openNow,
            String todayHours,
            String availability,
            String lastConfirmed
    ) {
    }
}
