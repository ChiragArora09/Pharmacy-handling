package com.health.common.events;

import java.util.UUID;

// Payload of refill.due. One prescription that is near or past its due date.
// Dates are text (yyyy-MM-dd).
//
//   reason     REFILL_DUE, or RENEWAL_NEEDED when no refill is left.
//   scanDate   the day the scan was run for. Normally today; an operator can run a scan for another day to test the stages.
//   Pharmacy name and phone are copied in so the reminder can name the pharmacy without another call.
//   Contact details are not copied in: notification-service asks patient-service when it sends.
public record RefillDueEvent(
        UUID prescriptionId,
        UUID patientId,
        UUID pharmacyId,
        String pharmacyName,
        String pharmacyPhone,
        String medicationName,
        String reason,
        String dueDate,
        int refillsRemaining,
        String scanDate
) {
}
