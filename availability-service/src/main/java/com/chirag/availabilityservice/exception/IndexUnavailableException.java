package com.chirag.availabilityservice.exception;

// Redis cannot be reached. A search answers 503 "try again" instead of an empty list,
// because an empty list would read as "nobody has it".
public class IndexUnavailableException extends RuntimeException {
    public IndexUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
