package com.chirag.prescriptionservice.exception;

// patient-service did not answer (it is down, too slow, or the circuit breaker is open).
// Answered with HTTP 503 and "try again". Nothing is saved when this happens.
public class PatientServiceUnavailableException extends RuntimeException {
    public PatientServiceUnavailableException(String message) {
        super(message);
    }

    public PatientServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
