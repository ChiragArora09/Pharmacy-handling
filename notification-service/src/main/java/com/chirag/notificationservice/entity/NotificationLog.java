package com.chirag.notificationservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "notification_log")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "notification_id", columnDefinition = "CHAR(36)")
    private UUID notificationId;

    // Cross-service references -- plain UUIDs, no JPA relationships.
    @Column(name = "patient_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID patientId;

    @Column(name = "prescription_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID prescriptionId;

    // Snapshot of the template code used at send time, not a live JPA
    // relationship -- an audit log should reflect what was actually sent even
    // if the template is later edited or removed.
    @Column(name = "template_code", nullable = false, length = 50)
    private String templateCode;

    // Channel and recipient are empty only when the status is SKIPPED: the patient had
    // no usable contact, so there was nothing to record.
    @Enumerated(EnumType.STRING)
    @Column(name = "channel")
    private Channel channel;

    @Column(name = "recipient", length = 255)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    // Stops repeats: built from message type, prescription, due date or fill, stage and
    // channel. The database refuses a second row with the same key.
    @Column(name = "dedupe_key", nullable = false, unique = true, length = 255)
    private String dedupeKey;

    // The words that were sent (or would have been sent), so the history does not depend on the template.
    @Column(name = "subject", length = 255)
    private String subject;

    @Column(name = "message", length = 1000)
    private String message;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    public enum Channel {
        EMAIL, SMS
    }

    public enum Status {
        SENT, FAILED, QUEUED, SKIPPED
    }
}
