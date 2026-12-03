package com.chirag.refillschedulerservice.job;

import com.chirag.refillschedulerservice.dto.RunResponse;
import com.chirag.refillschedulerservice.exception.ConflictException;
import com.chirag.refillschedulerservice.service.ScanService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// The daily scan, at the time set in app.scan.cron (default 07:00 India time). "-" switches it off.
@Component
public class DailyScanJob {

    private static final Logger log = LoggerFactory.getLogger(DailyScanJob.class);

    private final ScanService scanService;

    public DailyScanJob(ScanService scanService) {
        this.scanService = scanService;
    }

    @Scheduled(cron = "${app.scan.cron:0 0 7 * * *}", zone = "Asia/Kolkata")
    public void runDaily() {
        try {
            RunResponse result = scanService.run(scanService.today());
            log.info("Daily scan finished: {}", result.status());
        } catch (ConflictException e) {
            log.warn("Daily scan skipped: {}", e.getMessage());
        }
    }
}
