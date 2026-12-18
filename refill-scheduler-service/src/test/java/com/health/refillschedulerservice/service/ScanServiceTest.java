package com.health.refillschedulerservice.service;

import com.health.common.events.RefillDueEvent;
import com.health.refillschedulerservice.client.DueClient;
import com.health.refillschedulerservice.client.DueClient.DueItem;
import com.health.refillschedulerservice.client.DueClient.DuePage;
import com.health.refillschedulerservice.client.DueClient.Medication;
import com.health.refillschedulerservice.client.PharmacyClient;
import com.health.refillschedulerservice.client.PharmacyClient.PharmacyInfo;
import com.health.refillschedulerservice.client.RefillDuePublisher;
import com.health.refillschedulerservice.dto.RunResponse;
import com.health.refillschedulerservice.entity.SchedulerRun;
import com.health.refillschedulerservice.exception.BusinessRuleViolationException;
import com.health.refillschedulerservice.exception.ConflictException;
import com.health.refillschedulerservice.exception.ServiceUnavailableException;
import com.health.refillschedulerservice.repository.SchedulerRunRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// "Today" is Thursday 3 Dec 2026 in India. The other services and Kafka are small fakes written as lambdas.
class ScanServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private static final UUID MUMBAI = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private final List<RefillDueEvent> calls = new ArrayList<>();
    private final List<SchedulerRun> saved = new ArrayList<>();
    private final List<String> windows = new ArrayList<>();
    private List<List<DueItem>> pages = new ArrayList<>();
    private Consumer<RefillDueEvent> kafka = event -> { };
    private int pharmacyLookups;
    private boolean pharmacyMissing;
    private boolean listingDown;
    private ScanService service;

    @BeforeEach
    void setUp() {
        DueClient due = (from, to, page, size) -> {
            windows.add(from + ".." + to + " page " + page + " size " + size);
            if (listingDown) {
                throw new ServiceUnavailableException("prescription-service cannot be reached");
            }
            return new DuePage(pages.get(page), page, page == pages.size() - 1);
        };
        PharmacyClient pharmacies = id -> {
            pharmacyLookups++;
            return pharmacyMissing ? Optional.empty() : Optional.of(new PharmacyInfo(id, "Sai Krupa Chemists", "022-26401234"));
        };
        RefillDuePublisher publisher = event -> {
            calls.add(event);
            kafka.accept(event);
        };
        SchedulerRunRepository runs = mock(SchedulerRunRepository.class);
        when(runs.save(any(SchedulerRun.class))).thenAnswer(inv -> {
            SchedulerRun run = inv.getArgument(0);
            run.setRunId(UUID.randomUUID());
            saved.add(run);
            return run;
        });
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T01:30:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new ScanService(due, pharmacies, publisher, runs, clock, 14, 7, 2, 3);
    }

    private static DueItem item(int n, String due, String reason) {
        return new DueItem(UUID.fromString("30000000-0000-4000-8000-00000000000" + n), UUID.fromString("20000000-0000-4000-8000-00000000000" + n),
                MUMBAI, "RX-" + n, new Medication("Dolo 650"), due, 2, reason);
    }

    @Test
    void aScan_asksForTheWindow_pageByPage_andPublishesAnEventForEveryPrescription() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE"), item(2, "2026-12-03", "REFILL_DUE")),
                List.of(item(3, "2026-11-28", "RENEWAL_NEEDED")));

        RunResponse result = service.run(TODAY);

        assertThat(windows).containsExactly("2026-11-19..2026-12-10 page 0 size 2", "2026-11-19..2026-12-10 page 1 size 2");
        assertThat(calls).hasSize(3);
        RefillDueEvent first = calls.get(0);
        assertThat(first.reason()).isEqualTo("REFILL_DUE");
        assertThat(first.dueDate()).isEqualTo("2026-12-06");
        assertThat(first.prescriptionId().toString()).endsWith("1");
        assertThat(first.pharmacyId()).isEqualTo(MUMBAI);
        assertThat(first.refillsRemaining()).isEqualTo(2);
        assertThat(first.medicationName()).isEqualTo("Dolo 650");
        assertThat(first.pharmacyName()).isEqualTo("Sai Krupa Chemists");
        assertThat(first.pharmacyPhone()).isEqualTo("022-26401234");
        assertThat(first.scanDate()).isEqualTo("2026-12-03");
        assertThat(calls.get(2).reason()).isEqualTo("RENEWAL_NEEDED");
        assertThat(result.status()).isEqualTo("SUCCESS");
        assertThat(result.scanned()).isEqualTo(3);
        assertThat(result.published()).isEqualTo(3);
    }

    @Test
    void theRunIsLoggedOnce_withTheCounts() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE")));

        RunResponse result = service.run(TODAY);

        assertThat(saved).hasSize(1);
        SchedulerRun run = saved.get(0);
        assertThat(run.getStatus()).isEqualTo(SchedulerRun.RunStatus.SUCCESS);
        assertThat(run.getPrescriptionsScanned()).isEqualTo(1);
        assertThat(run.getRefillsFlagged()).isEqualTo(1);
        assertThat(run.getRunStartedAt()).isNotNull();
        assertThat(run.getRunCompletedAt()).isNotNull();
        assertThat(result.runId()).isEqualTo(run.getRunId());
    }

    @Test
    void thePharmacyIsLookedUpOncePerScan_notOncePerPrescription() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE"), item(2, "2026-12-06", "REFILL_DUE")),
                List.of(item(3, "2026-12-06", "REFILL_DUE")));

        service.run(TODAY);

        assertThat(pharmacyLookups).isEqualTo(1);
    }

    @Test
    void anEmptyDay_isASuccess_withNothingScanned() {
        pages = List.of(List.of());

        RunResponse result = service.run(TODAY);

        assertThat(result.status()).isEqualTo("SUCCESS");
        assertThat(result.scanned()).isZero();
        assertThat(calls).isEmpty();
    }

    @Test
    void oneEventKafkaRefuses_makesTheRunPartial_andTheScanGoesOn() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE"), item(2, "2026-12-06", "REFILL_DUE")));
        kafka = event -> {
            if (event.prescriptionId().toString().endsWith("1")) {
                throw new ServiceUnavailableException("Kafka did not take the refill-due event: timeout");
            }
        };

        RunResponse result = service.run(TODAY);

        assertThat(result.status()).isEqualTo("PARTIAL");
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.published()).isEqualTo(1);
        assertThat(result.errorMessage()).contains("Kafka did not take");
        assertThat(saved.get(0).getStatus()).isEqualTo(SchedulerRun.RunStatus.PARTIAL);
        assertThat(saved.get(0).getRefillsFlagged()).isEqualTo(1);
    }

    @Test
    void kafkaDown_theScanStopsAfterThreeEventsInARow_andIsLoggedFailed() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE"), item(2, "2026-12-06", "REFILL_DUE")),
                List.of(item(3, "2026-12-06", "REFILL_DUE"), item(4, "2026-12-06", "REFILL_DUE")),
                List.of(item(5, "2026-12-06", "REFILL_DUE")));
        kafka = event -> {
            throw new ServiceUnavailableException("Kafka did not take the refill-due event: down");
        };

        RunResponse result = service.run(TODAY);

        assertThat(calls).hasSize(3);
        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.errorMessage()).contains("Kafka did not take").contains("stopped after 3");
        assertThat(saved.get(0).getStatus()).isEqualTo(SchedulerRun.RunStatus.FAILED);
        assertThat(windows).hasSize(2);
    }

    @Test
    void aSuccessBetweenFailures_resetsTheCountOfFailuresInARow() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE"), item(2, "2026-12-06", "REFILL_DUE")),
                List.of(item(3, "2026-12-06", "REFILL_DUE"), item(4, "2026-12-06", "REFILL_DUE")),
                List.of(item(5, "2026-12-06", "REFILL_DUE")));
        kafka = event -> {
            if (!event.prescriptionId().toString().endsWith("3")) {
                throw new ServiceUnavailableException("Kafka did not take the refill-due event: slow");
            }
        };

        RunResponse result = service.run(TODAY);

        assertThat(calls).hasSize(5);
        assertThat(result.status()).isEqualTo("PARTIAL");
        assertThat(result.failed()).isEqualTo(4);
    }

    @Test
    void prescriptionServiceDown_theRunIsLoggedFailed_withNothingSent() {
        listingDown = true;
        pages = List.of(List.of());

        RunResponse result = service.run(TODAY);

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.errorMessage()).contains("prescription-service cannot be reached");
        assertThat(calls).isEmpty();
        assertThat(saved).hasSize(1);
    }

    @Test
    void aMissingPharmacy_failsThatPrescriptionOnly() {
        pharmacyMissing = true;
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE")));

        RunResponse result = service.run(TODAY);

        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errorMessage()).contains("Pharmacy not found").contains("RX-1");
        assertThat(calls).isEmpty();
    }

    @Test
    void aDateThatCannotBeRead_failsThatPrescriptionOnly() {
        pages = List.of(List.of(item(1, "soon", "REFILL_DUE"), item(2, "2026-12-06", "REFILL_DUE")));

        RunResponse result = service.run(TODAY);

        assertThat(result.status()).isEqualTo("PARTIAL");
        assertThat(calls).hasSize(1);
    }

    @Test
    void aScanForAnotherDay_usesThatDayForTheWindowAndTheEvent() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE")));

        service.run(LocalDate.of(2026, 12, 6));

        assertThat(windows.get(0)).startsWith("2026-11-22..2026-12-13");
        assertThat(calls.get(0).scanDate()).isEqualTo("2026-12-06");
    }

    @Test
    void aScanNeedsADate() {
        assertThatThrownBy(() -> service.run(null)).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void aSecondScanWhileOneRuns_isRefused_andTheFlagIsFreedAfterwards() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE")));
        List<Throwable> inner = new ArrayList<>();
        kafka = event -> {
            try {
                service.run(TODAY);
            } catch (RuntimeException e) {
                inner.add(e);
            }
        };

        service.run(TODAY);

        assertThat(inner).hasSize(1);
        assertThat(inner.get(0)).isInstanceOf(ConflictException.class);
        // The flag is free again: a later scan runs.
        kafka = event -> { };
        assertThat(service.run(TODAY).status()).isEqualTo("SUCCESS");
    }

    @Test
    void theFlagIsFreedEvenWhenTheScanBlowsUp() {
        pages = List.of(List.of(item(1, "2026-12-06", "REFILL_DUE")));
        kafka = event -> {
            throw new IllegalStateException("bug");
        };

        assertThatThrownBy(() -> service.run(TODAY)).isInstanceOf(IllegalStateException.class);

        kafka = event -> { };
        assertThat(service.run(TODAY).status()).isEqualTo("SUCCESS");
    }
}
