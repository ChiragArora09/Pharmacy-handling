package com.chirag.notificationservice.sender;

import com.chirag.notificationservice.entity.NotificationLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

// Writes the message to the log instead of sending it. Enough to prove the reminder loop works end to end.
@Component
public class LogOnlySender implements MessageSender {

    private static final Logger log = LoggerFactory.getLogger(LogOnlySender.class);

    @Override
    public void send(NotificationLog.Channel channel, String recipient, String subject, String body) {
        log.info("[{} to {}] {} | {}", channel, recipient, subject, body);
    }
}
