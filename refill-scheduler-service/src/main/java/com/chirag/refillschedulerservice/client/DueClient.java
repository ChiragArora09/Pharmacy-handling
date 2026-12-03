package com.chirag.refillschedulerservice.client;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// What the scheduler reads from prescription-service: the prescriptions that are due. An interface, so tests can use a fake.
public interface DueClient {

    // One page of GET /api/v1/prescriptions/due. Throws ServiceUnavailableException when prescription-service gives no usable answer.
    DuePage findDue(LocalDate from, LocalDate to, int page, int size);

    // Dates stay text (yyyy-MM-dd) here, exactly as prescription-service sends them.
    record DuePage(List<DueItem> content, int page, boolean last) {
        public List<DueItem> content() {
            return content == null ? List.of() : content;
        }
    }

    record DueItem(UUID prescriptionId, UUID patientId, UUID pharmacyId, String rxNumber, Medication medication,
                   String nextRefillDueDate, Integer refillsRemaining, String reason) {
    }

    record Medication(String name) {
    }
}
