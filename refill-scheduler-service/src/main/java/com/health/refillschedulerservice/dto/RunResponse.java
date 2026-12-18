package com.health.refillschedulerservice.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

// What one scan did.
//   scanned     due prescriptions looked at
//   published   refill-due events Kafka accepted. notification-service decides what to send for each one
//               (too early, already sent, no email) and keeps its own history, so the scan does not see that.
//   failed      prescriptions that could not be handled; the next scan tries them again
// status: SUCCESS, PARTIAL (some failed) or FAILED (nothing worked, or the scan stopped early).
public record RunResponse(
        UUID runId,
        LocalDate scanDate,
        String status,
        int scanned,
        int published,
        int failed,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime completedAt
) {}
