package com.chirag.refillschedulerservice.service;

import com.chirag.refillschedulerservice.client.DueClient;
import com.chirag.refillschedulerservice.client.DueClient.DueItem;
import com.chirag.refillschedulerservice.client.DueClient.DuePage;
import com.chirag.refillschedulerservice.client.NotificationClient;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderCall;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderOutcome;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderRejectedException;
import com.chirag.refillschedulerservice.client.PharmacyClient;
import com.chirag.refillschedulerservice.client.PharmacyClient.PharmacyInfo;
import com.chirag.refillschedulerservice.dto.RunHistoryItem;
import com.chirag.refillschedulerservice.dto.RunResponse;
import com.chirag.refillschedulerservice.entity.SchedulerRun;
import com.chirag.refillschedulerservice.exception.BusinessRuleViolationException;
import com.chirag.refillschedulerservice.exception.ConflictException;
import com.chirag.refillschedulerservice.exception.ServiceUnavailableException;
import com.chirag.refillschedulerservice.repository.SchedulerRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

// The daily scan. It asks prescription-service for every prescription due in a window of days, and for each one asks
// notification-service to send the reminder. notification-service decides the stage and skips repeats, so running the
// scan twice on one day is harmless.
//
// Not transactional on purpose: the work is calls to other services. Only the run log row is saved, once, at the end.
@Service
public class ScanService {

    private static final Logger log = LoggerFactory.getLogger(ScanService.class);

    private final DueClient dueClient;
    private final PharmacyClient pharmacyClient;
    private final NotificationClient notificationClient;
    private final SchedulerRunRepository runs;
    private final Clock clock;
    private final int lookBackDays;
    private final int lookAheadDays;
    private final int pageSize;
    private final int maxConsecutiveFailures;
    // One scan at a time. A second request while one runs is answered 409.
    private final AtomicBoolean running = new AtomicBoolean(false);

    public ScanService(DueClient dueClient, PharmacyClient pharmacyClient, NotificationClient notificationClient,
                       SchedulerRunRepository runs, Clock clock,
                       @Value("${app.scan.look-back-days:14}") int lookBackDays,
                       @Value("${app.scan.look-ahead-days:7}") int lookAheadDays,
                       @Value("${app.scan.page-size:100}") int pageSize,
                       @Value("${app.scan.max-consecutive-failures:3}") int maxConsecutiveFailures) {
        this.dueClient = dueClient;
        this.pharmacyClient = pharmacyClient;
        this.notificationClient = notificationClient;
        this.runs = runs;
        this.clock = clock;
        this.lookBackDays = lookBackDays;
        this.lookAheadDays = lookAheadDays;
        this.pageSize = Math.min(Math.max(1, pageSize), 100);
        this.maxConsecutiveFailures = Math.max(1, maxConsecutiveFailures);
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public RunResponse run(LocalDate scanDate) {
        if (scanDate == null) {
            throw new BusinessRuleViolationException("A scan needs a date");
        }
        if (!running.compareAndSet(false, true)) {
            throw new ConflictException("A scan is already running. Wait for it to finish.");
        }
        try {
            return scan(scanDate);
        } finally {
            running.set(false);
        }
    }

    public List<RunHistoryItem> recentRuns() {
        return runs.findTop20ByOrderByRunStartedAtDesc().stream().map(RunHistoryItem::of).toList();
    }

    private RunResponse scan(LocalDate scanDate) {
        LocalDateTime started = LocalDateTime.now(clock);
        Tally tally = new Tally();
        Map<UUID, Optional<PharmacyInfo>> pharmacies = new HashMap<>();
        LocalDate from = scanDate.minusDays(lookBackDays);
        LocalDate to = scanDate.plusDays(lookAheadDays);
        boolean stopped = false;

        try {
            int page = 0;
            boolean last = false;
            while (!last && !stopped) {
                DuePage due = dueClient.findDue(from, to, page, pageSize);
                for (DueItem item : due.content()) {
                    if (!handle(item, scanDate, pharmacies, tally)) {
                        stopped = true;
                        break;
                    }
                }
                last = due.last() || due.content().isEmpty();
                page++;
            }
        } catch (ServiceUnavailableException e) {
            // The list of due prescriptions could not be read at all.
            tally.fail(e.getMessage());
            stopped = true;
        }

        SchedulerRun.RunStatus status = statusOf(tally, stopped);
        LocalDateTime completed = LocalDateTime.now(clock);
        SchedulerRun saved = runs.save(SchedulerRun.builder()
                .runStartedAt(started)
                .runCompletedAt(completed)
                .prescriptionsScanned(tally.scanned)
                .refillsFlagged(tally.flagged)
                .status(status)
                .errorMessage(tally.firstError == null ? null : cut(tally.firstError, 1000))
                .build());
        log.info("Scan for {}: {} ({} scanned, {} flagged, {} failed)", scanDate, status, tally.scanned, tally.flagged, tally.failed);
        return new RunResponse(saved.getRunId(), scanDate, status.name(), tally.scanned, tally.sent, tally.duplicates,
                tally.skipped, tally.notYet, tally.failed, tally.firstError == null ? null : cut(tally.firstError, 1000),
                started, completed);
    }

    // Returns false when the scan must stop (too many calls in a row got no answer).
    private boolean handle(DueItem item, LocalDate scanDate, Map<UUID, Optional<PharmacyInfo>> pharmacies, Tally tally) {
        tally.scanned++;
        try {
            LocalDate dueDate = LocalDate.parse(item.nextRefillDueDate());
            PharmacyInfo pharmacy = pharmacies
                    .computeIfAbsent(item.pharmacyId(), id -> pharmacyClient.find(id))
                    .orElse(null);
            if (pharmacy == null) {
                tally.fail("Pharmacy not found for prescription " + item.rxNumber());
                tally.noAnswerInARow = 0;
                return true;
            }
            ReminderOutcome outcome = notificationClient.remind(new ReminderCall(
                    item.patientId(), item.prescriptionId(), item.reason(), dueDate.toString(),
                    item.medication() == null ? "your medicine" : item.medication().name(),
                    pharmacy.name(), pharmacy.phone(), scanDate.toString()));
            tally.noAnswerInARow = 0;
            tally.add(outcome);
            return true;
        } catch (ReminderRejectedException | DateTimeParseException e) {
            tally.fail("Prescription " + item.rxNumber() + ": " + e.getMessage());
            tally.noAnswerInARow = 0;
            return true;
        } catch (ServiceUnavailableException e) {
            tally.fail(e.getMessage());
            tally.noAnswerInARow++;
            if (tally.noAnswerInARow >= maxConsecutiveFailures) {
                tally.firstError = tally.firstError + " (scan stopped after " + maxConsecutiveFailures + " failed calls in a row)";
                return false;
            }
            return true;
        }
    }

    // SUCCESS when nothing failed. PARTIAL when some prescriptions worked and some failed.
    // FAILED when nothing worked, or the scan stopped early.
    private static SchedulerRun.RunStatus statusOf(Tally tally, boolean stopped) {
        if (stopped || (tally.failed > 0 && tally.handled() == 0)) {
            return SchedulerRun.RunStatus.FAILED;
        }
        return tally.failed > 0 ? SchedulerRun.RunStatus.PARTIAL : SchedulerRun.RunStatus.SUCCESS;
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static class Tally {
        int scanned;
        int flagged;
        int sent;
        int duplicates;
        int skipped;
        int notYet;
        int failed;
        int noAnswerInARow;
        String firstError;

        void add(ReminderOutcome outcome) {
            if (outcome.notYet()) {
                notYet++;
                return;
            }
            sent += outcome.sent();
            duplicates += outcome.duplicate();
            skipped += outcome.skipped();
            if (outcome.sent() > 0) {
                flagged++;
            }
            if (outcome.failed() > 0) {
                fail("A message could not be sent; the next scan tries again");
            }
        }

        void fail(String message) {
            failed++;
            if (firstError == null) {
                firstError = message;
            }
        }

        // Prescriptions whose reminder request got an answer that was not a failure.
        int handled() {
            return scanned - failed;
        }
    }
}
