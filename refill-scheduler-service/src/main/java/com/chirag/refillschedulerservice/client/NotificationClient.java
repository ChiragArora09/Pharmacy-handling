package com.chirag.refillschedulerservice.client;

import java.util.UUID;

// What the scheduler asks notification-service to do. An interface, so tests can use a fake.
public interface NotificationClient {

    // Throws ServiceUnavailableException when notification-service gives no usable answer (down, slow, or a 5xx),
    // and ReminderRejectedException when it refuses this one reminder (a 4xx, for example "no such patient").
    // Sending the same reminder again is safe: notification-service answers duplicate and sends nothing.
    ReminderOutcome remind(ReminderCall call);

    // Dates stay text (yyyy-MM-dd). scanDate is the day the scan is for.
    record ReminderCall(UUID patientId, UUID prescriptionId, String reason, String dueDate, String medicationName,
                        String pharmacyName, String pharmacyPhone, String scanDate) {
    }

    record ReminderOutcome(String stage, boolean notYet, int sent, int duplicate, int skipped, int failed) {
    }

    // This one reminder was refused. The scan goes on with the next one.
    class ReminderRejectedException extends RuntimeException {
        public ReminderRejectedException(String message) {
            super(message);
        }
    }
}
