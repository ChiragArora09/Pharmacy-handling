package com.chirag.refillschedulerservice.exception;

// Another service did not give a usable answer (down, too slow, or refused our token).
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }

    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
