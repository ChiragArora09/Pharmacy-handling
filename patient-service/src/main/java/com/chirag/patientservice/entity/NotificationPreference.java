package com.chirag.patientservice.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "notification_preferences",
       uniqueConstraints = @UniqueConstraint(columnNames = {"patient_id", "channel"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Same-service relationship -- patients and notification_preferences live in
    // the same schema, so a real JPA @ManyToOne backed by a DB foreign key is
    // correct here. Contrast with Patient.preferredPharmacyId above, which
    // crosses a service boundary and stays a plain UUID.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false, columnDefinition = "CHAR(36)")
    private Patient patient;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false)
    private Channel channel;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    // 1 to 7 days, the same rule as the database CHECK. Checking here too gives a clear
    // error message instead of a raw database error.
    @Min(1)
    @Max(7)
    @Column(name = "reminder_days_before", nullable = false)
    private Integer reminderDaysBefore;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public enum Channel {
        EMAIL, SMS, PUSH
    }
}
