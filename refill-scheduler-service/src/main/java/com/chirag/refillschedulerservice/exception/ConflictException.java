package com.chirag.refillschedulerservice.exception;

// The request cannot be done now, for example another scan is still running. Answered with HTTP 409.
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
