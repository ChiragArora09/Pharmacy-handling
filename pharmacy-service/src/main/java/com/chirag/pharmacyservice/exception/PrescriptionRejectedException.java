package com.chirag.pharmacyservice.exception;

// prescription-service answered, but refused (for example the prescription was cancelled a moment ago).
// Answered with HTTP 409 and the reason it gave.
public class PrescriptionRejectedException extends RuntimeException {
    public PrescriptionRejectedException(String message) {
        super(message);
    }
}
