package com.health.common.events;

import java.util.UUID;

// Payload of fill.status-changed. A fill was requested (fromStatus is empty, toStatus PENDING) or moved to a new status.
// Statuses are the names used by pharmacy-service: PENDING, IN_PROGRESS, READY_FOR_PICKUP, OUT_OF_STOCK, PICKED_UP,
// FAILED, CANCELLED. changedAt is text in UTC. note is the reason the pharmacy or patient wrote, if any.
public record FillStatusChangedEvent(
        UUID fillId,
        UUID prescriptionId,
        UUID patientId,
        UUID pharmacyId,
        String pharmacyName,
        String pharmacyPhone,
        String medicationName,
        String fromStatus,
        String toStatus,
        String note,
        String changedAt
) {
}
