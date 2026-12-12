package com.chirag.notificationservice.sender;

import com.chirag.notificationservice.entity.NotificationLog;

// Hands one message to the outside world. SmtpSender sends email (Mailpit while you build); LogOnlySender only logs.
// app.mail.sender chooses which one runs.
// Throws a RuntimeException when the message could not be delivered.
public interface MessageSender {

    void send(NotificationLog.Channel channel, String recipient, String subject, String body);
}
