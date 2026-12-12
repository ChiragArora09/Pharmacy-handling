package com.chirag.notificationservice.sender;

import com.chirag.notificationservice.entity.NotificationLog;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SmtpSenderTest {

    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final SmtpSender sender = new SmtpSender(mail, "Refill Sync <noreply@refillsync.local>");

    @Test
    void sendsAPlainTextEmail() {
        sender.send(NotificationLog.Channel.EMAIL, "rohan@example.in", "Your Dolo 650 is ready", "Namaste Rohan");

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        assertThat(sent.getValue().getFrom()).isEqualTo("Refill Sync <noreply@refillsync.local>");
        assertThat(sent.getValue().getTo()).containsExactly("rohan@example.in");
        assertThat(sent.getValue().getSubject()).isEqualTo("Your Dolo 650 is ready");
        assertThat(sent.getValue().getText()).isEqualTo("Namaste Rohan");
    }

    @Test
    void aServerError_goesUp_soTheReminderIsLoggedFailed() {
        doThrow(new IllegalStateException("Connection refused")).when(mail).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> sender.send(NotificationLog.Channel.EMAIL, "a@b.in", "s", "b"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void onlyEmailIsSupported() {
        assertThatThrownBy(() -> sender.send(NotificationLog.Channel.SMS, "9820012345", "s", "b"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
