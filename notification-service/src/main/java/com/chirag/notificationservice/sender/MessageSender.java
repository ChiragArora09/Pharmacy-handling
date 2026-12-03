package com.chirag.notificationservice.sender;

import com.chirag.notificationservice.entity.NotificationLog;

// Hands one message to the outside world. Step 4 has only the log-only sender; Step 5 adds email through Mailpit
// behind this same interface, so nothing else changes.
// Throws a RuntimeException when the message could not be delivered.
public interface MessageSender {

    void send(NotificationLog.Channel channel, String recipient, String subject, String body);
}
