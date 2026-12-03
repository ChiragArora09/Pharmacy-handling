package com.chirag.refillschedulerservice.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

// What one scan did.
//   scanned          due prescriptions looked at
//   remindersSent    messages that went out now
//   duplicates       reminders that had already gone out (the repeat protection)
//   skipped          patients with no usable contact (one SKIPPED row each)
//   notYet           prescriptions whose first reminder is still days away
//   failed           prescriptions that could not be handled; the next scan tries them again
// status: SUCCESS, PARTIAL (some failed) or FAILED (nothing worked, or the scan stopped early).
public record RunResponse(
        UUID runId,
        LocalDate scanDate,
        String status,
        int scanned,
        int remindersSent,
        int duplicates,
        int skipped,
        int notYet,
        int failed,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime completedAt
) {}
