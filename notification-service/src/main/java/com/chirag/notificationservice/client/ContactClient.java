package com.chirag.notificationservice.client;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

// What notification-service asks patient-service: how to reach a patient. An interface, so tests can use a fake.
public interface ContactClient {

    // Empty when there is no such patient. Throws PatientServiceUnavailableException when patient-service
    // does not answer, after the retries.
    Optional<Contact> find(UUID patientId);

    record Contact(UUID patientId, String firstName, String lastName, String email, String phone,
                   boolean active, List<Preference> preferences) {
        public List<Preference> preferences() {
            return preferences == null ? List.of() : preferences;
        }
    }

    // channel is EMAIL or SMS (text, as patient-service sends it).
    record Preference(String channel, boolean enabled, int reminderDaysBefore) {
    }
}
