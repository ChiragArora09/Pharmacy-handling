package com.chirag.common.events;

import java.util.UUID;

// Payload of pharmacy.stock-updated. The latest status of one drug at one pharmacy (IN_STOCK, LOW or OUT).
// The version of the stock row is the envelope's aggregateVersion. updatedAt is text in UTC.
public record StockUpdatedEvent(
        UUID pharmacyId,
        String drugKey,
        String stockStatus,
        String updatedAt
) {
}
