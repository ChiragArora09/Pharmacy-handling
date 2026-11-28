package com.chirag.pharmacyservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

// Append-only: one row for every status change of a fill. @Immutable tells Hibernate
// never to update these rows, and the code only ever inserts.
@Entity
@Immutable
@Table(name = "fill_status_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FillStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id")
    private Long historyId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fill_record_id", nullable = false, columnDefinition = "CHAR(36)")
    private FillRecord fillRecord;

    // Null on the first row, written when the fill is created.
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status")
    private FillRecord.FillStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false)
    private FillRecord.FillStatus toStatus;

    // A login email, or "system" for the daily job.
    @Column(name = "changed_by", length = 255)
    private String changedBy;

    @Column(name = "note", length = 500)
    private String note;

    @CreationTimestamp
    @Column(name = "changed_at", nullable = false, updatable = false)
    private LocalDateTime changedAt;
}
