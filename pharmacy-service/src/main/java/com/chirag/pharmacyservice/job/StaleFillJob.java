package com.chirag.pharmacyservice.job;

import com.chirag.pharmacyservice.dto.response.MaintenanceResult;
import com.chirag.pharmacyservice.service.FillService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

// Every day at 03:00 India time: a fill that has stayed open (PENDING, IN_PROGRESS, READY_FOR_PICKUP or
// OUT_OF_STOCK) without moving for 14 days becomes FAILED, and reminders resume. A forgotten pickup would
// otherwise pause reminders for that prescription for ever.
//
// This class is not transactional on purpose: each fill is closed in its own transaction, so if
// prescription-service is down for one of them, that one is skipped and tried again tomorrow.
@Component
public class StaleFillJob {

    private static final Logger log = LoggerFactory.getLogger(StaleFillJob.class);

    private final FillService fillService;

    public StaleFillJob(FillService fillService) {
        this.fillService = fillService;
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Kolkata")
    public void runDaily() {
        MaintenanceResult result = run();
        log.info("Stale-fill job: {} failed, {} skipped", result.failed(), result.skipped());
    }

    // Also called by the ADMIN endpoint.
    public MaintenanceResult run() {
        int failed = 0;
        int skipped = 0;
        for (UUID id : fillService.findStaleFillIds()) {
            try {
                if (fillService.failStaleFill(id)) {
                    failed++;
                }
            } catch (RuntimeException e) {
                skipped++;
                log.warn("Stale fill {} could not be closed now: {}", id, e.getMessage());
            }
        }
        return new MaintenanceResult(failed, skipped);
    }
}
