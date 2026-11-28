package com.chirag.pharmacyservice.exception;

// The data is in a state that does not allow this, for example a stale version or a refill that is already open. Answered with HTTP 409.
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
