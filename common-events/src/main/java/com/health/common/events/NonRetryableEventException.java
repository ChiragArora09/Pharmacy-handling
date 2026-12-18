package com.health.common.events;

// An event that can never be processed, however often it is tried: broken JSON, a missing field, a rule that
// refuses it. It goes straight to the dead-letter topic and the consumer carries on with the next event.
public class NonRetryableEventException extends RuntimeException {

    public NonRetryableEventException(String message) {
        super(message);
    }

    public NonRetryableEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
