package com.chirag.notificationservice.exception;

// The mail server did not take a message that was triggered by an event. Thrown after the log row is marked FAILED,
// so the Kafka consumer tries the event again (and the next try sends the message instead of skipping it).
public class MessageNotSentException extends RuntimeException {
    public MessageNotSentException(String message, Throwable cause) {
        super(message, cause);
    }
}
