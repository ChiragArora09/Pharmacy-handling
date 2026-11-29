package com.chirag.pharmacyservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

// The table also has an "open_prescription_id" column that MySQL fills in by itself. It is what
// allows only one open fill per prescription, so it is not mapped here.
@Entity
@Table(name = "fill_records")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FillRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "fill_record_id", columnDefinition = "CHAR(36)")
    private UUID fillRecordId;

    // Cross-service references to prescription-service and patient-service -- plain UUIDs.
    @Column(name = "prescription_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID prescriptionId;

    @Column(name = "patient_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID patientId;

    // Copied from the prescription when the fill is requested, so events can name the drug.
    @Column(name = "medication_name", nullable = false, length = 255)
    private String medicationName;

    // Same-service relationship, real FK.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pharmacy_id", nullable = false, columnDefinition = "CHAR(36)")
    private Pharmacy pharmacy;

    // Sent by the app with each refill request. Unique per patient, so a retry finds the first fill.
    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "fill_status", nullable = false)
    private FillStatus fillStatus;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "filled_at")
    private LocalDateTime filledAt;

    @Column(name = "picked_up_at")
    private LocalDateTime pickedUpAt;

    @Column(name = "notes", length = 500)
    private String notes;

    // Hibernate adds 1 on every update and refuses an update made from an out-of-date copy,
    // so two people changing the same fill cannot overwrite each other (the API answers 409).
    // Leave it null when building a new fill: Hibernate sets it.
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public enum FillStatus {
        PENDING, IN_PROGRESS, READY_FOR_PICKUP, PICKED_UP, OUT_OF_STOCK, FAILED, CANCELLED
    }
}
