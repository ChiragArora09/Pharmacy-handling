package com.chirag.refillschedulerservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "scheduler_runs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SchedulerRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "run_id", columnDefinition = "CHAR(36)")
    private UUID runId;

    @Column(name = "run_started_at", nullable = false)
    private LocalDateTime runStartedAt;

    @Column(name = "run_completed_at")
    private LocalDateTime runCompletedAt;

    @Column(name = "prescriptions_scanned", nullable = false)
    private int prescriptionsScanned;

    @Column(name = "refills_flagged", nullable = false)
    private int refillsFlagged;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private RunStatus status;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public enum RunStatus {
        SUCCESS, FAILED, PARTIAL
    }
}
