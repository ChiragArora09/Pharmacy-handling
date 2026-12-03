package com.chirag.notificationservice.service;

import com.chirag.notificationservice.client.ContactClient;
import com.chirag.notificationservice.client.ContactClient.Contact;
import com.chirag.notificationservice.client.ContactClient.Preference;
import com.chirag.notificationservice.dto.ReminderReason;
import com.chirag.notificationservice.dto.ReminderRequest;
import com.chirag.notificationservice.dto.ReminderResult;
import com.chirag.notificationservice.entity.NotificationLog;
import com.chirag.notificationservice.entity.NotificationTemplate;
import com.chirag.notificationservice.exception.PatientServiceUnavailableException;
import com.chirag.notificationservice.exception.ResourceNotFoundException;
import com.chirag.notificationservice.repository.NotificationLogRepository;
import com.chirag.notificationservice.repository.NotificationTemplateRepository;
import com.chirag.notificationservice.sender.MessageSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// The log is a small in-memory map keyed by dedupe key, so these tests behave like the unique index does.
// "Today" is Thursday 3 Dec 2026 in India.
class ReminderServiceTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID RX = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    private ContactClient contacts;
    private NotificationLogRepository logs;
    private final Map<String, NotificationLog> table = new HashMap<>();
    private final List<String> sent = new ArrayList<>();
    private boolean senderFails;
    private boolean raceOnSave;
    private ReminderService service;

    @BeforeEach
    void setUp() {
        contacts = mock(ContactClient.class);
        NotificationTemplateRepository templates = mock(NotificationTemplateRepository.class);
        logs = mock(NotificationLogRepository.class);
        MessageSender sender = (channel, recipient, subject, body) -> {
            if (senderFails) {
                throw new IllegalStateException("mail server is down");
            }
            sent.add(recipient + " | " + subject + " | " + body);
        };
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T04:30:00Z"), ZoneId.of("Asia/Kolkata"));

        when(templates.findByTemplateCode(anyString())).thenAnswer(inv -> Optional.of(template(inv.getArgument(0))));
        when(logs.findByDedupeKey(anyString())).thenAnswer(inv -> Optional.ofNullable(table.get((String) inv.getArgument(0))));
        when(logs.saveAndFlush(any(NotificationLog.class))).thenAnswer(inv -> {
            NotificationLog row = inv.getArgument(0);
            if (raceOnSave || table.containsKey(row.getDedupeKey())) {
                throw new DataIntegrityViolationException("duplicate dedupe_key");
            }
            row.setNotificationId(UUID.randomUUID());
            table.put(row.getDedupeKey(), row);
            return row;
        });
        when(logs.save(any(NotificationLog.class))).thenAnswer(inv -> {
            NotificationLog row = inv.getArgument(0);
            table.put(row.getDedupeKey(), row);
            return row;
        });
        service = new ReminderService(contacts, templates, logs, sender, clock, 3, 3);
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(true, "rohan@example.in", new Preference("EMAIL", true, 3))));
    }

    private static NotificationTemplate template(String code) {
        return NotificationTemplate.builder().templateCode(code).channel(NotificationTemplate.Channel.EMAIL)
                .subject(code + ": {{medication}}")
                .bodyTemplate("Namaste {{firstName}}, {{medication}} due {{dueDate}} at {{pharmacyName}} {{pharmacyPhone}}").build();
    }

    private static Contact rohan(boolean active, String email, Preference... preferences) {
        return new Contact(ROHAN, "Rohan", "Mehta", email, "9820012345", active, List.of(preferences));
    }

    private static ReminderRequest request(LocalDate due, ReminderReason reason) {
        return new ReminderRequest(ROHAN, RX, reason, due, "Dolo 650", "Sai Krupa Chemists", "022-26401234", null);
    }

    @Test
    void inTheLeadWindow_oneEmailIsSent_withTheTemplateFilledIn_andLogged() {
        ReminderResult result = service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));

        assertThat(result).isEqualTo(new ReminderResult("LEAD", false, 1, 0, 0, 0));
        assertThat(sent).containsExactly("rohan@example.in | REFILL_DUE: Dolo 650 | Namaste Rohan, Dolo 650 due 2026-12-06 at Sai Krupa Chemists 022-26401234");
        NotificationLog row = table.values().iterator().next();
        assertThat(row.getStatus()).isEqualTo(NotificationLog.Status.SENT);
        assertThat(row.getSentAt()).isNotNull();
        assertThat(row.getMessage()).startsWith("Namaste Rohan");
        assertThat(row.getDedupeKey()).isEqualTo("REMINDER:" + RX + ":2026-12-06:LEAD:EMAIL");
    }

    @Test
    void theSameRequestAgain_sendsNothing_becauseOfTheDedupeKey() {
        service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));

        ReminderResult again = service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));

        assertThat(again).isEqualTo(new ReminderResult("LEAD", false, 0, 1, 0, 0));
        assertThat(sent).hasSize(1);
        assertThat(table).hasSize(1);
    }

    @Test
    void aLaterStageOfTheSameCycle_isAnotherReminder() {
        service.remind(request(TODAY.plusDays(2), ReminderReason.REFILL_DUE));

        ReminderRequest onTheDay = new ReminderRequest(ROHAN, RX, ReminderReason.REFILL_DUE, TODAY.plusDays(2), "Dolo 650",
                "Sai Krupa Chemists", "022-26401234", TODAY.plusDays(2));
        ReminderResult second = service.remind(onTheDay);

        assertThat(second.stage()).isEqualTo("DUE_DAY");
        assertThat(second.sent()).isEqualTo(1);
        assertThat(sent).hasSize(2);
    }

    @Test
    void tooEarly_sendsNothing_andWritesNoRow() {
        ReminderResult result = service.remind(request(TODAY.plusDays(10), ReminderReason.REFILL_DUE));

        assertThat(result).isEqualTo(ReminderResult.tooEarly());
        assertThat(sent).isEmpty();
        assertThat(table).isEmpty();
    }

    @Test
    void anOperatorCanRunTheScanForAnotherDay() {
        ReminderRequest request = new ReminderRequest(ROHAN, RX, ReminderReason.REFILL_DUE, TODAY.plusDays(10), "Dolo 650",
                "Sai Krupa Chemists", "022-26401234", TODAY.plusDays(7));

        assertThat(service.remind(request).stage()).isEqualTo("LEAD");
    }

    @Test
    void noRefillsLeft_usesTheRenewalTemplate() {
        service.remind(request(TODAY, ReminderReason.RENEWAL_NEEDED));

        assertThat(sent.get(0)).contains("RENEWAL_NEEDED: Dolo 650");
    }

    @Test
    void overdue_usesTheOverdueTemplate() {
        service.remind(request(TODAY.minusDays(4), ReminderReason.REFILL_DUE));

        assertThat(sent.get(0)).contains("REFILL_OVERDUE: Dolo 650");
    }

    @Test
    void thePatientsOwnLeadTimeDecidesWhenTheFirstReminderGoes() {
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(true, "rohan@example.in", new Preference("EMAIL", true, 7))));

        assertThat(service.remind(request(TODAY.plusDays(6), ReminderReason.REFILL_DUE)).stage()).isEqualTo("LEAD");
    }

    @Test
    void noChannelSwitchedOn_givesOneSkippedRow_noMessage_andARepeatIsNotAnotherRow() {
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(true, "rohan@example.in", new Preference("EMAIL", false, 3))));

        ReminderResult first = service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));
        ReminderResult second = service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));

        assertThat(first).isEqualTo(new ReminderResult("LEAD", false, 0, 0, 1, 0));
        assertThat(second).isEqualTo(new ReminderResult("LEAD", false, 0, 1, 0, 0));
        assertThat(sent).isEmpty();
        NotificationLog row = table.values().iterator().next();
        assertThat(row.getStatus()).isEqualTo(NotificationLog.Status.SKIPPED);
        assertThat(row.getChannel()).isNull();
        assertThat(row.getRecipient()).isNull();
    }

    @Test
    void aSwitchedOffAccount_isSkipped_evenWithEmailOn() {
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(false, "rohan@example.in", new Preference("EMAIL", true, 3))));

        assertThat(service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE)).skipped()).isEqualTo(1);
        assertThat(sent).isEmpty();
    }

    @Test
    void onlySmsOn_isSkipped_becauseSmsIsNotBuiltYet() {
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(true, "rohan@example.in", new Preference("SMS", true, 3))));

        assertThat(service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE)).skipped()).isEqualTo(1);
    }

    @Test
    void aBlankEmailAddress_isSkipped() {
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(true, " ", new Preference("EMAIL", true, 3))));

        assertThat(service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE)).skipped()).isEqualTo(1);
    }

    @Test
    void aSenderFailure_isLoggedAsFailed_andTheNextRequestTriesAgainAndSendsOnce() {
        senderFails = true;
        ReminderResult first = service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));
        assertThat(first.failed()).isEqualTo(1);
        NotificationLog row = table.values().iterator().next();
        assertThat(row.getStatus()).isEqualTo(NotificationLog.Status.FAILED);
        assertThat(row.getErrorMessage()).contains("mail server is down");

        senderFails = false;
        ReminderResult retry = service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));
        assertThat(retry.sent()).isEqualTo(1);
        assertThat(table).hasSize(1);
        assertThat(table.values().iterator().next().getStatus()).isEqualTo(NotificationLog.Status.SENT);

        assertThat(service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE)).duplicate()).isEqualTo(1);
        assertThat(sent).hasSize(1);
    }

    @Test
    void twoRequestsAtTheSameMoment_theLoserSendsNothing() {
        raceOnSave = true;

        ReminderResult result = service.remind(request(TODAY.plusDays(3), ReminderReason.REFILL_DUE));

        assertThat(result.duplicate()).isEqualTo(1);
        assertThat(sent).isEmpty();
    }

    @Test
    void aMissingPatient_is404() {
        when(contacts.find(ROHAN)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.remind(request(TODAY, ReminderReason.REFILL_DUE)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void patientServiceDown_nothingIsLogged_andTheErrorReachesTheCaller() {
        when(contacts.find(ROHAN)).thenThrow(new PatientServiceUnavailableException("down"));

        assertThatThrownBy(() -> service.remind(request(TODAY, ReminderReason.REFILL_DUE)))
                .isInstanceOf(PatientServiceUnavailableException.class);
        assertThat(table).isEmpty();
        assertThat(sent).isEmpty();
    }
}
