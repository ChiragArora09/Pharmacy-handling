package com.health.notificationservice.acceptance;

import com.health.notificationservice.client.ContactClient;
import com.health.notificationservice.client.ContactClient.Contact;
import com.health.notificationservice.client.ContactClient.Preference;
import com.health.notificationservice.dto.ReminderReason;
import com.health.notificationservice.dto.ReminderRequest;
import com.health.notificationservice.dto.ReminderResult;
import com.health.notificationservice.entity.NotificationLog;
import com.health.notificationservice.sender.MessageSender;
import com.health.notificationservice.service.ReminderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Acceptance 7: the daily scan can report the same due prescription again and again (a repeated scan, an operator
// "run now", a restart). The patient must get one reminder. Real MySQL in Docker, so the unique dedupe key is the real one.
// The patient lookup and the mail sender are fakes: nothing leaves the test.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.security.jwt.secret=" + ReminderDedupeIT.SECRET,
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
class ReminderDedupeIT {

    static final String SECRET = "acceptance-test-secret-0123456789-abcdefghij";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("notification_db");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306)
                + "/notification_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockBean
    ContactClient contacts;
    @MockBean
    MessageSender sender;

    @Autowired
    ReminderService reminders;
    @Autowired
    JdbcTemplate jdbc;

    private UUID patientWithEmail() {
        UUID patientId = UUID.randomUUID();
        when(contacts.find(patientId)).thenReturn(Optional.of(new Contact(patientId, "Rohan", "Mehta",
                "rohan@example.in", "9820000001", true, List.of(new Preference("EMAIL", true, 3)))));
        return patientId;
    }

    private ReminderRequest request(UUID patientId, UUID prescriptionId, LocalDate due) {
        // scanDate = the due date, so the reminder is the "due today" one whatever day the test runs.
        return new ReminderRequest(patientId, prescriptionId, ReminderReason.REFILL_DUE, due,
                "Dolo 650", "Sai Krupa Medicals", "022-26401234", due);
    }

    private int rows(UUID prescriptionId, NotificationLog.Status status) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM notification_log WHERE prescription_id = ? AND status = ?",
                Integer.class, prescriptionId.toString(), status.name());
        return count == null ? 0 : count;
    }

    @Test
    void acceptance7_theSameDueReminderReportedManyTimesIsSentOnce() {
        reset(sender);
        UUID patientId = patientWithEmail();
        UUID rx = UUID.randomUUID();
        LocalDate due = LocalDate.now();

        ReminderResult first = reminders.remind(request(patientId, rx, due));
        ReminderResult second = reminders.remind(request(patientId, rx, due));
        ReminderResult third = reminders.remind(request(patientId, rx, due));

        assertThat(first.sent()).isEqualTo(1);
        assertThat(second.sent()).isZero();
        assertThat(second.duplicate()).isEqualTo(1);
        assertThat(third.sent()).isZero();
        assertThat(third.duplicate()).isEqualTo(1);

        verify(sender, times(1)).send(eq(NotificationLog.Channel.EMAIL), eq("rohan@example.in"), anyString(), anyString());
        assertThat(rows(rx, NotificationLog.Status.SENT)).isEqualTo(1);
        Integer all = jdbc.queryForObject("SELECT COUNT(*) FROM notification_log WHERE prescription_id = ?",
                Integer.class, rx.toString());
        assertThat(all).as("rows for this prescription").isEqualTo(1);
    }

    @Test
    void acceptance7_aFailedSendIsRetriedOnceAndThenNeverRepeated() {
        reset(sender);
        UUID patientId = patientWithEmail();
        UUID rx = UUID.randomUUID();
        LocalDate due = LocalDate.now();

        // The mail server is down for the first try only.
        doThrow(new RuntimeException("mail server down")).doNothing()
                .when(sender).send(any(), anyString(), anyString(), anyString());

        ReminderResult first = reminders.remind(request(patientId, rx, due));
        assertThat(first.failed()).isEqualTo(1);
        assertThat(rows(rx, NotificationLog.Status.FAILED)).isEqualTo(1);

        ReminderResult second = reminders.remind(request(patientId, rx, due));
        assertThat(second.sent()).isEqualTo(1);
        assertThat(rows(rx, NotificationLog.Status.SENT)).isEqualTo(1);
        assertThat(rows(rx, NotificationLog.Status.FAILED)).isZero();

        ReminderResult third = reminders.remind(request(patientId, rx, due));
        assertThat(third.sent()).isZero();
        assertThat(third.duplicate()).isEqualTo(1);

        verify(sender, times(2)).send(any(), anyString(), anyString(), anyString());
    }
}
