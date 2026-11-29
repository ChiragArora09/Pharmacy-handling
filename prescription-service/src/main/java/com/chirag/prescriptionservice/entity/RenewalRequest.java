package com.chirag.prescriptionservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

// The table also has an "open_prescription_id" column that MySQL fills in by itself. It is what allows only
// one pending request per prescription, so it is not mapped here.
@Entity
@Table(name = "renewal_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RenewalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "renewal_id", columnDefinition = "CHAR(36)")
    private UUID renewalId;

    @Column(name = "prescription_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID prescriptionId;

    @Column(name = "patient_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID patientId;

    @Column(name = "pharmacy_id", nullable = false, columnDefinition = "CHAR(36)")
    private UUID pharmacyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    @Column(name = "patient_note", length = 500)
    private String patientNote;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "new_prescription_id", columnDefinition = "CHAR(36)")
    private UUID newPrescriptionId;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decided_by", length = 100)
    private String decidedBy;

    // Hibernate adds 1 on every update and refuses an update made from an out-of-date copy (the API answers 409).
    // Leave it null when building a new request: Hibernate sets it.
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public enum Status {
        PENDING, APPROVED, DECLINED, CANCELLED
    }
}
