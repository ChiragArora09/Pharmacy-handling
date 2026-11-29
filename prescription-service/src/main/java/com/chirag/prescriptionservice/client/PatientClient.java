package com.chirag.prescriptionservice.client;

import java.util.Optional;
import java.util.UUID;

// What prescription-service asks patient-service. An interface, so the tests can use a fake.
public interface PatientClient {

    // Empty when there is no such patient. Throws PatientServiceUnavailableException when patient-service does not answer.
    Optional<PatientStatus> find(UUID patientId);

    record PatientStatus(UUID patientId, boolean active) {
    }
}
