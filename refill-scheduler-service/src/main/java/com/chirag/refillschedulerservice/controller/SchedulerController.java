package com.chirag.refillschedulerservice.controller;

import com.chirag.refillschedulerservice.dto.RunHistoryItem;
import com.chirag.refillschedulerservice.dto.RunResponse;
import com.chirag.refillschedulerservice.service.ScanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// For the operator, not for patients or pharmacies. The gateway (Step 7) never routes /internal to the outside.
@Tag(name = "Scheduler", description = "Operator only: the ADMIN login.")
@RestController
@RequestMapping("/internal/scheduler")
public class SchedulerController {

    private final ScanService scanService;

    public SchedulerController(ScanService scanService) {
        this.scanService = scanService;
    }

    @Operation(summary = "Run a scan now",
            description = "Does what the daily scan does, once. With no date it scans for today in India. With a date it scans "
                    + "as if that day were today, which is how you test the reminder stages. Running it again for the same day sends nothing new, because notification-service sends each reminder once. "
                    + "The answer says how many prescriptions were looked at and what happened to each. 409 when a scan is already running.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/runs")
    public RunResponse run(
            @Parameter(description = "Scan as if this were today, yyyy-MM-dd. Optional.", example = "2026-12-03")
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return scanService.run(date != null ? date : scanService.today());
    }

    @Operation(summary = "The last 20 scans", description = "Newest first: when it ran, how many prescriptions it looked at, and its status.")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/runs")
    public List<RunHistoryItem> recent() {
        return scanService.recentRuns();
    }
}
