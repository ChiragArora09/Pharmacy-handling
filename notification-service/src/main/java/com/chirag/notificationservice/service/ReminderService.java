package com.chirag.notificationservice.service;

import com.chirag.notificationservice.client.ContactClient;
import com.chirag.notificationservice.client.ContactClient.Contact;
import com.chirag.notificationservice.client.ContactClient.Preference;
import com.chirag.notificationservice.dto.ReminderRequest;
import com.chirag.notificationservice.dto.ReminderResult;
import com.chirag.notificationservice.entity.NotificationLog;
import com.chirag.notificationservice.entity.NotificationTemplate;
import com.chirag.notificationservice.exception.ResourceNotFoundException;
import com.chirag.notificationservice.repository.NotificationLogRepository;
import com.chirag.notificationservice.repository.NotificationTemplateRepository;
import com.chirag.notificationservice.sender.MessageSender;
import com.chirag.notificationservice.service.ReminderPlanner.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Decides and sends the reminder for one due prescription.
//
// Not transactional on purpose: every row is saved by itself. The log row is saved first (QUEUED), and only the
// request that manages to save it sends the message. The unique dedupe key is what makes a repeated scan, or two
// requests at the same moment, send one message.
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    private final ContactClient contactClient;
    private final NotificationTemplateRepository templates;
    private final NotificationLogRepository logs;
    private final MessageSender sender;
    private final Clock clock;
    private final int defaultLeadDays;
    private final int overdueAfterDays;

    public ReminderService(ContactClient contactClient,
                           NotificationTemplateRepository templates,
                           NotificationLogRepository logs,
                           MessageSender sender,
                           Clock clock,
                           @Value("${app.reminders.default-lead-days:3}") int defaultLeadDays,
                           @Value("${app.reminders.overdue-after-days:3}") int overdueAfterDays) {
        this.contactClient = contactClient;
        this.templates = templates;
        this.logs = logs;
        this.sender = sender;
        this.clock = clock;
        this.defaultLeadDays = defaultLeadDays;
        this.overdueAfterDays = overdueAfterDays;
    }

    public ReminderResult remind(ReminderRequest request) {
        LocalDate today = request.scanDate() != null ? request.scanDate() : LocalDate.now(clock);
        Contact contact = contactClient.find(request.patientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found: " + request.patientId()));

        List<Target> targets = emailTargets(contact);
        if (!contact.active() || targets.isEmpty()) {
            return skip(request, today);
        }

        Counts counts = new Counts();
        for (Target target : targets) {
            Stage stage = ReminderPlanner.stageFor(request.dueDate(), today, target.leadDays(), overdueAfterDays);
            if (stage == null) {
                continue;
            }
            counts.stage = stage;
            deliver(request, contact, target, stage, counts);
        }
        if (counts.stage == null) {
            return ReminderResult.tooEarly();
        }
        return counts.toResult();
    }

    // The patient cannot be reached (account off, or no email channel switched on). One SKIPPED row, never retried.
    private ReminderResult skip(ReminderRequest request, LocalDate today) {
        Stage stage = ReminderPlanner.stageFor(request.dueDate(), today, defaultLeadDays, overdueAfterDays);
        if (stage == null) {
            return ReminderResult.tooEarly();
        }
        String key = ReminderPlanner.dedupeKey(request.prescriptionId(), request.dueDate(), stage, "NONE");
        if (logs.findByDedupeKey(key).isPresent()) {
            return new ReminderResult(stage.name(), false, 0, 1, 0, 0);
        }
        NotificationLog row = NotificationLog.builder()
                .patientId(request.patientId())
                .prescriptionId(request.prescriptionId())
                .templateCode(ReminderPlanner.templateFor(request.reason(), stage))
                .status(NotificationLog.Status.SKIPPED)
                .dedupeKey(key)
                .errorMessage("No usable contact: the account is off or no email channel is switched on")
                .build();
        try {
            logs.saveAndFlush(row);
        } catch (DataIntegrityViolationException e) {
            return new ReminderResult(stage.name(), false, 0, 1, 0, 0);
        }
        log.info("Reminder skipped for patient {}: no usable contact", request.patientId());
        return new ReminderResult(stage.name(), false, 0, 0, 1, 0);
    }

    private void deliver(ReminderRequest request, Contact contact, Target target, Stage stage, Counts counts) {
        String key = ReminderPlanner.dedupeKey(request.prescriptionId(), request.dueDate(), stage, "EMAIL");
        NotificationLog row = logs.findByDedupeKey(key).orElse(null);
        if (row != null && row.getStatus() != NotificationLog.Status.FAILED && row.getStatus() != NotificationLog.Status.QUEUED) {
            counts.duplicate++;
            return;
        }

        String code = ReminderPlanner.templateFor(request.reason(), stage);
        NotificationTemplate template = templates.findByTemplateCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Message template not found: " + code));
        Map<String, String> values = new HashMap<>();
        values.put("firstName", contact.firstName());
        values.put("medication", request.medicationName());
        values.put("dueDate", request.dueDate().toString());
        values.put("pharmacyName", request.pharmacyName());
        values.put("pharmacyPhone", request.pharmacyPhone());
        String subject = TemplateRenderer.render(template.getSubject(), values);
        String body = TemplateRenderer.render(template.getBodyTemplate(), values);

        if (row == null) {
            row = NotificationLog.builder()
                    .patientId(request.patientId())
                    .prescriptionId(request.prescriptionId())
                    .templateCode(code)
                    .channel(NotificationLog.Channel.EMAIL)
                    .recipient(target.address())
                    .status(NotificationLog.Status.QUEUED)
                    .dedupeKey(key)
                    .subject(cut(subject, 255))
                    .message(cut(body, 1000))
                    .build();
            try {
                row = logs.saveAndFlush(row);
            } catch (DataIntegrityViolationException e) {
                // Another request saved the same reminder a moment ago, and it sends it.
                counts.duplicate++;
                return;
            }
        }

        try {
            sender.send(NotificationLog.Channel.EMAIL, target.address(), subject, body);
            row.setStatus(NotificationLog.Status.SENT);
            row.setSentAt(LocalDateTime.now(clock));
            row.setErrorMessage(null);
            counts.sent++;
        } catch (RuntimeException e) {
            row.setStatus(NotificationLog.Status.FAILED);
            row.setErrorMessage(cut("Sending failed: " + e.getMessage(), 500));
            counts.failed++;
            log.warn("Reminder to patient {} could not be sent: {}", request.patientId(), e.getMessage());
        }
        logs.save(row);
    }

    // Email is the only channel in the MVP. A patient needs an enabled EMAIL setting and an email address.
    private List<Target> emailTargets(Contact contact) {
        List<Target> targets = new ArrayList<>();
        if (contact.email() == null || contact.email().isBlank()) {
            return targets;
        }
        for (Preference preference : contact.preferences()) {
            if ("EMAIL".equals(preference.channel()) && preference.enabled()) {
                int lead = preference.reminderDaysBefore() > 0 ? preference.reminderDaysBefore() : defaultLeadDays;
                targets.add(new Target(contact.email(), lead));
            }
        }
        return targets;
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    private record Target(String address, int leadDays) {
    }

    private static class Counts {
        Stage stage;
        int sent;
        int duplicate;
        int failed;

        ReminderResult toResult() {
            return new ReminderResult(stage.name(), false, sent, duplicate, 0, failed);
        }
    }
}
