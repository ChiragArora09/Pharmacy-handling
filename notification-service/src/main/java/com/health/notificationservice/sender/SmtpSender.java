package com.health.notificationservice.sender;

import com.health.notificationservice.entity.NotificationLog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

// Sends the message as a plain-text email through the SMTP server in spring.mail.* (Mailpit while you build).
// A refused or unreachable server throws a MailException (a RuntimeException), so the reminder is logged as FAILED.
@Component
@ConditionalOnProperty(name = "app.mail.sender", havingValue = "smtp", matchIfMissing = true)
public class SmtpSender implements MessageSender {

    private final JavaMailSender mail;
    private final String from;

    public SmtpSender(JavaMailSender mail, @Value("${app.mail.from:Refill Sync <noreply@refillsync.local>}") String from) {
        this.mail = mail;
        this.from = from;
    }

    @Override
    public void send(NotificationLog.Channel channel, String recipient, String subject, String body) {
        if (channel != NotificationLog.Channel.EMAIL) {
            throw new IllegalArgumentException("Only email can be sent for now, not " + channel);
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mail.send(message);
    }
}
