package com.chirag.refillschedulerservice.dto;

import com.chirag.refillschedulerservice.entity.SchedulerRun;

import java.time.LocalDateTime;
import java.util.UUID;

// One line of the run log (the scheduler_runs table).
public record RunHistoryItem(
        UUID runId,
        LocalDateTime startedAt,
        LocalDateTime completedAt,
        int prescriptionsScanned,
        int refillsFlagged,
        String status,
        String errorMessage
) {
    public static RunHistoryItem of(SchedulerRun run) {
        return new RunHistoryItem(run.getRunId(), run.getRunStartedAt(), run.getRunCompletedAt(),
                run.getPrescriptionsScanned(), run.getRefillsFlagged(), run.getStatus().name(), run.getErrorMessage());
    }
}
