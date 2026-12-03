package com.chirag.notificationservice.exception;

// patient-service did not answer (it is down, or too slow, even after the retries).
// Answered with HTTP 503. Nothing was logged, so the caller can simply send the same request again later.
public class PatientServiceUnavailableException extends RuntimeException {
    public PatientServiceUnavailableException(String message) {
        super(message);
    }

    public PatientServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
