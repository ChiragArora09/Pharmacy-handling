package com.chirag.refillschedulerservice.exception;

// The request is well formed but breaks a rule. Answered with HTTP 400.
public class BusinessRuleViolationException extends RuntimeException {
    public BusinessRuleViolationException(String message) {
        super(message);
    }
}
