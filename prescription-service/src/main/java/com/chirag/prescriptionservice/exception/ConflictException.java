package com.chirag.prescriptionservice.exception;

// The data already exists, for example a product code or an Rx number that is taken. Answered with HTTP 409.
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
