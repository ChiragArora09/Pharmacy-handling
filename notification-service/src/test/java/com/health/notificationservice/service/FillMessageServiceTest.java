package com.health.notificationservice.service;

import com.health.common.events.FillStatusChangedEvent;
import com.health.notificationservice.client.ContactClient;
import com.health.notificationservice.client.ContactClient.Contact;
import com.health.notificationservice.client.ContactClient.Preference;
import com.health.notificationservice.entity.NotificationLog;
import com.health.notificationservice.entity.NotificationTemplate;
import com.health.notificationservice.exception.MessageNotSentException;
import com.health.notificationservice.exception.PatientServiceUnavailableException;
import com.health.notificationservice.exception.ResourceNotFoundException;
import com.health.notificationservice.repository.NotificationLogRepository;
import com.health.notificationservice.repository.NotificationTemplateRepository;
import com.health.notificationservice.sender.MessageSender;
import com.health.notificationservice.service.FillMessageService.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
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

class FillMessageServiceTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID RX = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final UUID FILL = UUID.fromString("50000000-0000-4000-8000-000000000001");

    private ContactClient contacts;
    private final Map<String, NotificationLog> table = new HashMap<>();
    private final List<String> sent = new ArrayList<>();
    private boolean senderFails;
    private boolean raceOnSave;
    private FillMessageService service;

    @BeforeEach
    void setUp() {
        contacts = mock(ContactClient.class);
        NotificationTemplateRepository templates = mock(NotificationTemplateRepository.class);
        NotificationLogRepository logs = mock(NotificationLogRepository.class);
        MessageSender sender = (channel, recipient, subject, body) -> {
            if (senderFails) {
                throw new IllegalStateException("mail server is down");
            }
            sent.add(recipient + " | " + subject + " | " + body);
        };
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        when(templates.findByTemplateCode(anyString())).thenAnswer(inv -> Optional.of(NotificationTemplate.builder()
                .templateCode(inv.getArgument(0)).channel(NotificationTemplate.Channel.EMAIL)
                .subject(inv.getArgument(0) + ": {{medication}}")
                .bodyTemplate("Namaste {{firstName}}, {{medication}} at {{pharmacyName}} {{pharmacyPhone}} [{{reason}}]").build()));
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
        service = new FillMessageService(contacts, templates, logs, sender, clock);
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(true, "rohan@example.in", new Preference("EMAIL", true, 3))));
    }

    private static Contact rohan(boolean active, String email, Preference... preferences) {
        return new Contact(ROHAN, "Rohan", "Mehta", email, "9820012345", active, List.of(preferences));
    }

    private static FillStatusChangedEvent event(String to, String note) {
        return new FillStatusChangedEvent(FILL, RX, ROHAN, UUID.randomUUID(), "Sai Krupa Chemists", "022-26401234",
                "Dolo 650", "IN_PROGRESS", to, note, "2026-12-03T04:30:00Z");
    }

    @Test
    void readyForPickup_sendsTheReadyMessage_andLogsIt() {
        Outcome outcome = service.onFillChanged(event("READY_FOR_PICKUP", null));

        assertThat(outcome).isEqualTo(Outcome.SENT);
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0)).startsWith("rohan@example.in | READY_FOR_PICKUP: Dolo 650 | Namaste Rohan, Dolo 650 at Sai Krupa Chemists 022-26401234");
        NotificationLog row = table.get("FILL:" + FILL + ":READY_FOR_PICKUP:EMAIL");
        assertThat(row.getStatus()).isEqualTo(NotificationLog.Status.SENT);
        assertThat(row.getPrescriptionId()).isEqualTo(RX);
        assertThat(row.getSentAt()).isNotNull();
    }

    @Test
    void outOfStock_andFailed_sendTheProblemMessage_withThePharmaciesNote() {
        service.onFillChanged(event("OUT_OF_STOCK", "Waiting for the supplier"));
        service.onFillChanged(event("FAILED", null));

        assertThat(sent).hasSize(2);
        assertThat(sent.get(0)).contains("FILL_PROBLEM").contains("[Waiting for the supplier]");
        assertThat(sent.get(1)).contains("[the pharmacy could not complete this refill]");
    }

    @Test
    void anOutOfStockWithNoNote_usesAPlainSentence() {
        service.onFillChanged(event("OUT_OF_STOCK", "  "));
        assertThat(sent.get(0)).contains("[the medicine is out of stock right now]");
    }

    @Test
    void otherStatuses_sendNothing_andDoNotEvenAskForTheContact() {
        for (String status : List.of("PENDING", "IN_PROGRESS", "PICKED_UP", "CANCELLED")) {
            assertThat(service.onFillChanged(event(status, null))).isEqualTo(Outcome.IGNORED);
        }
        assertThat(sent).isEmpty();
        assertThat(table).isEmpty();
    }

    @Test
    void theSameEventTwice_sendsOneMessage() {
        service.onFillChanged(event("READY_FOR_PICKUP", null));

        assertThat(service.onFillChanged(event("READY_FOR_PICKUP", null))).isEqualTo(Outcome.DUPLICATE);
        assertThat(sent).hasSize(1);
    }

    @Test
    void aRaceOnTheSameEvent_isADuplicate_andSendsNothing() {
        raceOnSave = true;
        assertThat(service.onFillChanged(event("READY_FOR_PICKUP", null))).isEqualTo(Outcome.DUPLICATE);
        assertThat(sent).isEmpty();
    }

    @Test
    void aPatientWithNoEmailChannel_getsOneSkippedRow_andNoMessage() {
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(true, "rohan@example.in", new Preference("EMAIL", false, 3))));

        assertThat(service.onFillChanged(event("READY_FOR_PICKUP", null))).isEqualTo(Outcome.SKIPPED);
        assertThat(service.onFillChanged(event("READY_FOR_PICKUP", null))).isEqualTo(Outcome.DUPLICATE);

        assertThat(sent).isEmpty();
        assertThat(table).hasSize(1);
        assertThat(table.values().iterator().next().getStatus()).isEqualTo(NotificationLog.Status.SKIPPED);
    }

    @Test
    void aDeactivatedAccount_isSkipped() {
        when(contacts.find(ROHAN)).thenReturn(Optional.of(rohan(false, "rohan@example.in", new Preference("EMAIL", true, 3))));
        assertThat(service.onFillChanged(event("READY_FOR_PICKUP", null))).isEqualTo(Outcome.SKIPPED);
    }

    @Test
    void anUnknownPatient_isNotFound() {
        when(contacts.find(ROHAN)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.onFillChanged(event("READY_FOR_PICKUP", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void patientServiceDown_theErrorGoesUp_soTheEventIsRetried() {
        when(contacts.find(ROHAN)).thenThrow(new PatientServiceUnavailableException("down"));
        assertThatThrownBy(() -> service.onFillChanged(event("READY_FOR_PICKUP", null)))
                .isInstanceOf(PatientServiceUnavailableException.class);
        assertThat(table).isEmpty();
    }

    @Test
    void aMailServerFailure_marksTheRowFailed_andThrows_andTheRetrySendsIt() {
        senderFails = true;
        assertThatThrownBy(() -> service.onFillChanged(event("READY_FOR_PICKUP", null)))
                .isInstanceOf(MessageNotSentException.class).hasMessageContaining("mail server is down");
        NotificationLog row = table.get("FILL:" + FILL + ":READY_FOR_PICKUP:EMAIL");
        assertThat(row.getStatus()).isEqualTo(NotificationLog.Status.FAILED);
        assertThat(row.getErrorMessage()).contains("mail server is down");

        senderFails = false;
        assertThat(service.onFillChanged(event("READY_FOR_PICKUP", null))).isEqualTo(Outcome.SENT);
        assertThat(table.get("FILL:" + FILL + ":READY_FOR_PICKUP:EMAIL").getStatus()).isEqualTo(NotificationLog.Status.SENT);
        assertThat(sent).hasSize(1);
    }
}
