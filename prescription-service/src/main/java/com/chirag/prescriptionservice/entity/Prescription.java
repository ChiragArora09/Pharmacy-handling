package com.chirag.prescriptionservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "prescriptions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Prescription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "prescription_id", columnDefinition = "CHAR(36)")
    private UUID prescriptionId;

    // Cross-service reference to patient-service -- plain UUID, no @ManyToOne.
    @Column(name = "patient_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID patientId;

    // Same-service relationships -- real JPA associations, backed by DB FKs.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "medication_id", nullable = false)
    private Medication medication;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescriber_id", nullable = false)
    private Prescriber prescriber;

    // Cross-service reference to pharmacy-service -- plain UUID.
    @Column(name = "pharmacy_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID pharmacyId;

    @Column(name = "rx_number", nullable = false, unique = true, length = 50)
    private String rxNumber;

    @Column(name = "quantity_prescribed", nullable = false, precision = 10, scale = 2)
    private BigDecimal quantityPrescribed;

    @Column(name = "days_supply", nullable = false)
    private Integer daysSupply;

    @Column(name = "refills_authorized", nullable = false)
    private Integer refillsAuthorized;

    @Column(name = "refills_remaining", nullable = false)
    private Integer refillsRemaining;

    @Column(name = "last_filled_date")
    private LocalDate lastFilledDate;

    // What refill-scheduler-service scans for (GET /api/v1/prescriptions/due). Set by
    // prescription-service whenever a fill is recorded: the fill date + days_supply,
    // which is the day that supply runs out. Empty until the first fill.
    @Column(name = "next_refill_due_date")
    private LocalDate nextRefillDueDate;

    // Set while a refill is open at the pharmacy, so the due list skips this prescription.
    // Cleared when the fill is recorded. (pharmacy-service sets it in Step 3C.)
    @Column(name = "refill_requested_at")
    private LocalDate refillRequestedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    @Column(name = "written_date", nullable = false)
    private LocalDate writtenDate;

    @Column(name = "expiration_date")
    private LocalDate expirationDate;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public enum Status {
        ACTIVE, EXPIRED, CANCELLED, COMPLETED
    }
}
