package com.chirag.pharmacyservice.exception;

// prescription-service did not answer (it is down, too slow, or the circuit breaker is open).
// Answered with HTTP 503 and "try again". Nothing is saved when this happens.
public class PrescriptionServiceUnavailableException extends RuntimeException {
    public PrescriptionServiceUnavailableException(String message) {
        super(message);
    }

    public PrescriptionServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
