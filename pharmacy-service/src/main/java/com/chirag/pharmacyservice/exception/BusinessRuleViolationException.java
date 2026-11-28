package com.chirag.pharmacyservice.exception;

// A rule is broken, for example a move the fill is not allowed to make. Answered with HTTP 400.
public class BusinessRuleViolationException extends RuntimeException {
    public BusinessRuleViolationException(String message) {
        super(message);
    }
}
