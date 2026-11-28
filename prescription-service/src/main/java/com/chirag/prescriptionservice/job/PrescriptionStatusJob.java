package com.chirag.prescriptionservice.job;

import com.chirag.prescriptionservice.dto.response.HousekeepingResult;
import com.chirag.prescriptionservice.service.PrescriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// The daily check. To run it by hand, call POST /api/v1/prescriptions/maintenance/close-finished.
@Slf4j
@Component
@RequiredArgsConstructor
public class PrescriptionStatusJob {

    private final PrescriptionService prescriptionService;

    // Every day at 02:30 India time. (If the service is switched off at that time, that day's run is skipped.)
    @Scheduled(cron = "0 30 2 * * *", zone = "Asia/Kolkata")
    public void closeFinishedPrescriptions() {
        HousekeepingResult result = prescriptionService.closeFinishedPrescriptions();
        log.info("Daily prescription check: {} expired, {} completed", result.expired(), result.completed());
    }
}
