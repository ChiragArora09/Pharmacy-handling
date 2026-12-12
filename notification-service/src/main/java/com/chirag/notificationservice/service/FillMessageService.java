package com.chirag.notificationservice.service;

import com.chirag.common.events.FillStatusChangedEvent;
import com.chirag.notificationservice.client.ContactClient;
import com.chirag.notificationservice.client.ContactClient.Contact;
import com.chirag.notificationservice.client.ContactClient.Preference;
import com.chirag.notificationservice.entity.NotificationLog;
import com.chirag.notificationservice.entity.NotificationTemplate;
import com.chirag.notificationservice.exception.MessageNotSentException;
import com.chirag.notificationservice.exception.ResourceNotFoundException;
import com.chirag.notificationservice.repository.NotificationLogRepository;
import com.chirag.notificationservice.repository.NotificationTemplateRepository;
import com.chirag.notificationservice.sender.MessageSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

// Tells the patient about a fill: ready for pickup, out of stock, or failed. Triggered by fill.status-changed events.
//
//   READY_FOR_PICKUP           -> "Your medicine is ready"            (template READY_FOR_PICKUP)
//   OUT_OF_STOCK, FAILED       -> "There is a problem with a refill"  (template FILL_PROBLEM, the pharmacy's note is the reason)
//   anything else              -> no message (the patient sees those in the app)
//
// One message per fill and status: the dedupe key is FILL:{fillId}:{status}:{channel}. Kafka may deliver an event twice;
// the second time finds the row and does nothing. If the mail server is down the row is marked FAILED and an exception
// goes up, so the consumer retries the event.
@Service
public class FillMessageService {

    public enum Outcome {
        SENT, DUPLICATE, SKIPPED, IGNORED
    }

    private static final Logger log = LoggerFactory.getLogger(FillMessageService.class);

    private final ContactClient contactClient;
    private final NotificationTemplateRepository templates;
    private final NotificationLogRepository logs;
    private final MessageSender sender;
    private final Clock clock;

    public FillMessageService(ContactClient contactClient, NotificationTemplateRepository templates,
                              NotificationLogRepository logs, MessageSender sender, Clock clock) {
        this.contactClient = contactClient;
        this.templates = templates;
        this.logs = logs;
        this.sender = sender;
        this.clock = clock;
    }

    // Throws ResourceNotFoundException for an unknown patient (retrying cannot help),
    // PatientServiceUnavailableException when patient-service does not answer, and MessageNotSentException when the
    // mail server refuses (both can be retried).
    public Outcome onFillChanged(FillStatusChangedEvent event) {
        String templateCode = templateFor(event.toStatus());
        if (templateCode == null) {
            return Outcome.IGNORED;
        }
        Contact contact = contactClient.find(event.patientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found: " + event.patientId()));

        String address = emailAddress(contact);
        if (!contact.active() || address == null) {
            return skip(event, templateCode);
        }

        String key = key(event, "EMAIL");
        NotificationLog row = logs.findByDedupeKey(key).orElse(null);
        if (row != null && row.getStatus() != NotificationLog.Status.FAILED && row.getStatus() != NotificationLog.Status.QUEUED) {
            return Outcome.DUPLICATE;
        }

        NotificationTemplate template = templates.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ResourceNotFoundException("Message template not found: " + templateCode));
        Map<String, String> values = new HashMap<>();
        values.put("firstName", contact.firstName());
        values.put("medication", event.medicationName());
        values.put("pharmacyName", event.pharmacyName());
        values.put("pharmacyPhone", event.pharmacyPhone());
        values.put("reason", reasonFor(event));
        String subject = TemplateRenderer.render(template.getSubject(), values);
        String body = TemplateRenderer.render(template.getBodyTemplate(), values);

        if (row == null) {
            row = NotificationLog.builder()
                    .patientId(event.patientId())
                    .prescriptionId(event.prescriptionId())
                    .templateCode(templateCode)
                    .channel(NotificationLog.Channel.EMAIL)
                    .recipient(address)
                    .status(NotificationLog.Status.QUEUED)
                    .dedupeKey(key)
                    .subject(cut(subject, 255))
                    .message(cut(body, 1000))
                    .build();
            try {
                row = logs.saveAndFlush(row);
            } catch (DataIntegrityViolationException e) {
                // The same event is being handled at this moment by another thread.
                return Outcome.DUPLICATE;
            }
        }

        try {
            sender.send(NotificationLog.Channel.EMAIL, address, subject, body);
        } catch (RuntimeException e) {
            row.setStatus(NotificationLog.Status.FAILED);
            row.setErrorMessage(cut("Sending failed: " + e.getMessage(), 500));
            logs.save(row);
            log.warn("Message about fill {} to patient {} could not be sent: {}", event.fillId(), event.patientId(), e.getMessage());
            throw new MessageNotSentException("The mail server did not take the message: " + e.getMessage(), e);
        }
        row.setStatus(NotificationLog.Status.SENT);
        row.setSentAt(LocalDateTime.now(clock));
        row.setErrorMessage(null);
        logs.save(row);
        return Outcome.SENT;
    }

    static String templateFor(String toStatus) {
        if (toStatus == null) {
            return null;
        }
        return switch (toStatus) {
            case "READY_FOR_PICKUP" -> "READY_FOR_PICKUP";
            case "OUT_OF_STOCK", "FAILED" -> "FILL_PROBLEM";
            default -> null;
        };
    }

    // The pharmacy's own note when it wrote one, otherwise a plain sentence for the status.
    static String reasonFor(FillStatusChangedEvent event) {
        if (event.note() != null && !event.note().isBlank()) {
            return event.note().trim();
        }
        return "OUT_OF_STOCK".equals(event.toStatus())
                ? "the medicine is out of stock right now"
                : "the pharmacy could not complete this refill";
    }

    private Outcome skip(FillStatusChangedEvent event, String templateCode) {
        String key = key(event, "NONE");
        if (logs.findByDedupeKey(key).isPresent()) {
            return Outcome.DUPLICATE;
        }
        NotificationLog row = NotificationLog.builder()
                .patientId(event.patientId())
                .prescriptionId(event.prescriptionId())
                .templateCode(templateCode)
                .status(NotificationLog.Status.SKIPPED)
                .dedupeKey(key)
                .errorMessage("No usable contact: the account is off or no email channel is switched on")
                .build();
        try {
            logs.saveAndFlush(row);
        } catch (DataIntegrityViolationException e) {
            return Outcome.DUPLICATE;
        }
        log.info("Message about fill {} skipped for patient {}: no usable contact", event.fillId(), event.patientId());
        return Outcome.SKIPPED;
    }

    private static String key(FillStatusChangedEvent event, String channel) {
        return "FILL:" + event.fillId() + ":" + event.toStatus() + ":" + channel;
    }

    // Email is the only channel for now: an enabled EMAIL setting and an address.
    private static String emailAddress(Contact contact) {
        if (contact.email() == null || contact.email().isBlank()) {
            return null;
        }
        for (Preference preference : contact.preferences()) {
            if ("EMAIL".equals(preference.channel()) && preference.enabled()) {
                return contact.email();
            }
        }
        return null;
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
