package com.health.notificationservice.sender;

import com.health.notificationservice.entity.NotificationLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Writes the message to the log instead of sending it. Used when app.mail.sender is set to log (no mail server needed).
@Component
@ConditionalOnProperty(name = "app.mail.sender", havingValue = "log")
public class LogOnlySender implements MessageSender {

    private static final Logger log = LoggerFactory.getLogger(LogOnlySender.class);

    @Override
    public void send(NotificationLog.Channel channel, String recipient, String subject, String body) {
        log.info("[{} to {}] {} | {}", channel, recipient, subject, body);
    }
}
