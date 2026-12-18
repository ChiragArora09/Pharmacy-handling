package com.health.pharmacyservice.service;

import com.health.common.events.EventTypes;
import com.health.common.events.FillStatusChangedEvent;
import com.health.common.events.Topics;
import com.health.common.security.CurrentUser;
import com.health.common.security.Role;
import com.health.pharmacyservice.client.Eligibility;
import com.health.pharmacyservice.client.PrescriptionClient;
import com.health.pharmacyservice.dto.request.StatusChangeRequest;
import com.health.pharmacyservice.dto.response.FillHistoryResponse;
import com.health.pharmacyservice.dto.response.FillResponse;
import com.health.pharmacyservice.dto.response.FillStatsResponse;
import com.health.pharmacyservice.dto.response.FillSummaryResponse;
import com.health.pharmacyservice.entity.FillRecord;
import com.health.pharmacyservice.entity.FillRecord.FillStatus;
import com.health.pharmacyservice.entity.FillStatusHistory;
import com.health.pharmacyservice.entity.Pharmacy;
import com.health.pharmacyservice.exception.BusinessRuleViolationException;
import com.health.pharmacyservice.outbox.OutboxWriter;
import com.health.pharmacyservice.exception.ConflictException;
import com.health.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import com.health.pharmacyservice.exception.ResourceNotFoundException;
import com.health.pharmacyservice.repository.FillRecordRepository;
import com.health.pharmacyservice.repository.FillStatusHistoryRepository;
import com.health.pharmacyservice.repository.PharmacyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

// The repositories and prescription-service are mocks. "Now" is fixed: 27 Nov 2026, 10:00 in India.
class FillServiceTest {

    private static final UUID RX = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID NAMMA = UUID.fromString("10000000-0000-4000-8000-000000000007");
    private static final UUID FILL_ID = UUID.fromString("c0000000-0000-4000-8000-000000000001");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 27, 10, 0);

    private FillRecordRepository fills;
    private FillStatusHistoryRepository history;
    private PharmacyRepository pharmacies;
    private PrescriptionClient client;
    private OutboxWriter outbox;
    private FillService service;
    private Pharmacy saiKrupa;

    private final CurrentUser rohan = new CurrentUser(UUID.randomUUID(), Role.PATIENT, ROHAN, null);
    private final CurrentUser priya = new CurrentUser(UUID.randomUUID(), Role.PATIENT, PRIYA, null);
    private final CurrentUser meera = new CurrentUser(UUID.randomUUID(), Role.PHARMACY, null, SAI_KRUPA);
    private final CurrentUser suresh = new CurrentUser(UUID.randomUUID(), Role.PHARMACY, null, NAMMA);

    @BeforeEach
    void setUp() {
        fills = mock(FillRecordRepository.class);
        history = mock(FillStatusHistoryRepository.class);
        pharmacies = mock(PharmacyRepository.class);
        client = mock(PrescriptionClient.class);
        outbox = mock(OutboxWriter.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new FillService(fills, history, pharmacies, client, outbox, clock, 14);

        saiKrupa = Pharmacy.builder().pharmacyId(SAI_KRUPA).name("Sai Krupa Chemists & Druggists").phone("+91 22 2410 5566").build();
        when(pharmacies.findById(SAI_KRUPA)).thenReturn(Optional.of(saiKrupa));

        // Like the database: a new fill gets its id and version 0.
        when(fills.saveAndFlush(any(FillRecord.class))).thenAnswer(call -> {
            FillRecord f = call.getArgument(0);
            if (f.getFillRecordId() == null) {
                f.setFillRecordId(FILL_ID);
            }
            if (f.getVersion() == null) {
                f.setVersion(0L);
            }
            return f;
        });
    }

    // ------------------------------------------------------------------ helpers

    private Eligibility eligible(String fillType) {
        return new Eligibility(RX, true, "ELIGIBLE", "ok", fillType, ROHAN, SAI_KRUPA,
                new Eligibility.MedicationInfo("Dolo 650", "paracetamol", "650 mg", "tablet"));
    }

    private Eligibility refused(String reason, String message) {
        return new Eligibility(RX, false, reason, message, null, ROHAN, SAI_KRUPA,
                new Eligibility.MedicationInfo("Dolo 650", "paracetamol", "650 mg", "tablet"));
    }

    private FillRecord fill(FillStatus status, long version) {
        return FillRecord.builder().fillRecordId(FILL_ID).prescriptionId(RX).patientId(ROHAN).medicationName("Dolo 650")
                .pharmacy(saiKrupa).idempotencyKey("key-1").fillStatus(status)
                .requestedAt(NOW.minusDays(1)).version(version).updatedAt(NOW.minusDays(1)).build();
    }

    private StatusChangeRequest move(FillStatus to, long version) {
        return new StatusChangeRequest(to, version, null);
    }

    // The fill.status-changed events written to the outbox so far, in order.
    private List<FillStatusChangedEvent> events(int expected) {
        ArgumentCaptor<FillStatusChangedEvent> payload = ArgumentCaptor.forClass(FillStatusChangedEvent.class);
        verify(outbox, times(expected)).add(eq(Topics.FILL_STATUS_CHANGED), eq(EventTypes.FILL_STATUS_CHANGED),
                eq(RX.toString()), anyLong(), payload.capture());
        return payload.getAllValues();
    }

    private void noEvent() {
        verify(outbox, never()).add(any(), any(), any(), anyLong(), any());
    }

    private void theOutboxFails() {
        doThrow(new IllegalStateException("outbox down")).when(outbox).add(any(), any(), any(), anyLong(), any());
    }

    // ------------------------------------------------------------------ refill requests

    @Test
    void requestRefill_createsAPendingFillAtTheHomePharmacy_andAnnouncesIt() {
        when(client.checkEligibility(RX)).thenReturn(eligible("REFILL"));

        FillService.RefillResult result = service.requestRefill(rohan, RX, "tap-001");

        assertThat(result.created()).isTrue();
        FillResponse r = result.fill();
        assertThat(r.fillStatus()).isEqualTo(FillStatus.PENDING);
        assertThat(r.pharmacyId()).isEqualTo(SAI_KRUPA);
        assertThat(r.pharmacyName()).isEqualTo("Sai Krupa Chemists & Druggists");
        assertThat(r.patientId()).isEqualTo(ROHAN);
        assertThat(r.medicationName()).isEqualTo("Dolo 650");
        assertThat(r.requestedAt()).isEqualTo(NOW);
        assertThat(r.version()).isEqualTo(0L);

        ArgumentCaptor<FillStatusHistory> row = ArgumentCaptor.forClass(FillStatusHistory.class);
        verify(history).save(row.capture());
        assertThat(row.getValue().getFromStatus()).isNull();
        assertThat(row.getValue().getToStatus()).isEqualTo(FillStatus.PENDING);
        assertThat(row.getValue().getChangedBy()).isEqualTo("user " + rohan.userId());

        // One event, saved in the same transaction: the prescription-service pauses reminders when it reads it.
        FillStatusChangedEvent e = events(1).get(0);
        assertThat(e.fromStatus()).isNull();
        assertThat(e.toStatus()).isEqualTo("PENDING");
        assertThat(e.fillId()).isEqualTo(FILL_ID);
        assertThat(e.prescriptionId()).isEqualTo(RX);
        assertThat(e.patientId()).isEqualTo(ROHAN);
        assertThat(e.pharmacyId()).isEqualTo(SAI_KRUPA);
        assertThat(e.pharmacyName()).isEqualTo("Sai Krupa Chemists & Druggists");
        assertThat(e.pharmacyPhone()).isEqualTo("+91 22 2410 5566");
        assertThat(e.medicationName()).isEqualTo("Dolo 650");
        assertThat(e.changedAt()).isEqualTo("2026-11-27T04:30:00Z");
    }

    @Test
    void requestRefill_withTheSameKeyAgain_returnsTheFirstFill_andDoesNothingElse() {
        when(fills.findByPatientIdAndIdempotencyKey(ROHAN, "tap-001")).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));

        FillService.RefillResult result = service.requestRefill(rohan, RX, "tap-001");

        assertThat(result.created()).isFalse();
        assertThat(result.fill().fillRecordId()).isEqualTo(FILL_ID);
        verify(client, never()).checkEligibility(any());
        noEvent();
        verify(fills, never()).saveAndFlush(any());
        verify(history, never()).save(any());
    }

    @Test
    void requestRefill_theSameKeyForAnotherPrescription_isRefused() {
        when(fills.findByPatientIdAndIdempotencyKey(ROHAN, "tap-001")).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));
        UUID other = UUID.fromString("b0000000-0000-4000-8000-000000000002");

        assertThatThrownBy(() -> service.requestRefill(rohan, other, "tap-001"))
                .isInstanceOf(ConflictException.class).hasMessageContaining("different prescription");
    }

    @Test
    void requestRefill_whenAFillIsAlreadyOpen_isRefusedWithThePrescriptionServicesWords() {
        when(client.checkEligibility(RX)).thenReturn(
                refused("REFILL_ALREADY_REQUESTED", "A refill is already requested for this prescription."));

        assertThatThrownBy(() -> service.requestRefill(rohan, RX, "tap-002"))
                .isInstanceOf(ConflictException.class).hasMessage("A refill is already requested for this prescription.");
        verify(fills, never()).saveAndFlush(any());
        noEvent();
    }

    @Test
    void requestRefill_forSomeoneElsesPrescription_looksLikeItDoesNotExist() {
        when(client.checkEligibility(RX)).thenReturn(eligible("REFILL"));

        assertThatThrownBy(() -> service.requestRefill(priya, RX, "tap-003"))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(fills, never()).saveAndFlush(any());
    }

    @Test
    void requestRefill_whenPrescriptionServiceIsDown_createsNothing() {
        when(client.checkEligibility(RX)).thenThrow(new PrescriptionServiceUnavailableException("down"));

        assertThatThrownBy(() -> service.requestRefill(rohan, RX, "tap-004"))
                .isInstanceOf(PrescriptionServiceUnavailableException.class);
        verify(fills, never()).saveAndFlush(any());
        verify(history, never()).save(any());
    }

    @Test
    void requestRefill_ifTheEventCannotBeSaved_theErrorGoesUp_soTheTransactionRollsBack() {
        when(client.checkEligibility(RX)).thenReturn(eligible("REFILL"));
        theOutboxFails();

        assertThatThrownBy(() -> service.requestRefill(rohan, RX, "tap-005"))
                .isInstanceOf(IllegalStateException.class).hasMessage("outbox down");
    }

    @Test
    void requestRefill_needsAGoodKey() {
        assertThatThrownBy(() -> service.requestRefill(rohan, RX, "   ")).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.requestRefill(rohan, RX, null)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.requestRefill(rohan, RX, "k".repeat(65))).isInstanceOf(BusinessRuleViolationException.class);
        verify(client, never()).checkEligibility(any());
    }

    @Test
    void requestRefill_isOnlyForPatients() {
        assertThatThrownBy(() -> service.requestRefill(meera, RX, "tap-006")).isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ the original fill

    @Test
    void startOriginal_createsAPendingFill_andAnnouncesIt() {
        when(client.checkEligibility(RX)).thenReturn(eligible("ORIGINAL"));

        FillResponse r = service.startOriginal(meera, RX);

        assertThat(r.fillStatus()).isEqualTo(FillStatus.PENDING);
        ArgumentCaptor<FillRecord> saved = ArgumentCaptor.forClass(FillRecord.class);
        verify(fills).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getIdempotencyKey()).startsWith("ORIG-").hasSizeLessThanOrEqualTo(64);
        assertThat(events(1).get(0).toStatus()).isEqualTo("PENDING");
    }

    @Test
    void startOriginal_byAnotherPharmacy_isRefused() {
        when(client.checkEligibility(RX)).thenReturn(eligible("ORIGINAL"));

        assertThatThrownBy(() -> service.startOriginal(suresh, RX)).isInstanceOf(AccessDeniedException.class);
        verify(fills, never()).saveAndFlush(any());
    }

    @Test
    void startOriginal_whenTheFirstFillIsDone_pointsToARefill() {
        when(client.checkEligibility(RX)).thenReturn(eligible("REFILL"));

        assertThatThrownBy(() -> service.startOriginal(meera, RX))
                .isInstanceOf(ConflictException.class).hasMessageContaining("already done");
    }

    @Test
    void startOriginal_whenNotEligible_isRefused() {
        when(client.checkEligibility(RX)).thenReturn(refused("CANCELLED", "This prescription was cancelled."));

        assertThatThrownBy(() -> service.startOriginal(meera, RX))
                .isInstanceOf(ConflictException.class).hasMessage("This prescription was cancelled.");
    }

    // ------------------------------------------------------------------ status moves

    @Test
    void aFillGoesFromPendingToPickedUp_oneStepAtATime() {
        FillRecord f = fill(FillStatus.PENDING, 0);
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));

        service.changeStatus(meera, FILL_ID, move(FillStatus.IN_PROGRESS, 0));
        assertThat(f.getFillStatus()).isEqualTo(FillStatus.IN_PROGRESS);

        f.setVersion(1L);
        service.changeStatus(meera, FILL_ID, move(FillStatus.READY_FOR_PICKUP, 1));
        assertThat(f.getFilledAt()).isEqualTo(NOW);

        f.setVersion(2L);
        FillResponse done = service.changeStatus(meera, FILL_ID, move(FillStatus.PICKED_UP, 2));
        assertThat(done.fillStatus()).isEqualTo(FillStatus.PICKED_UP);
        assertThat(f.getPickedUpAt()).isEqualTo(NOW);

        // One event per move, in order. prescription-service records the fill when it reads PICKED_UP.
        List<FillStatusChangedEvent> sent = events(3);
        assertThat(sent).extracting(FillStatusChangedEvent::toStatus).containsExactly("IN_PROGRESS", "READY_FOR_PICKUP", "PICKED_UP");
        assertThat(sent).extracting(FillStatusChangedEvent::fromStatus).containsExactly("PENDING", "IN_PROGRESS", "READY_FOR_PICKUP");

        ArgumentCaptor<FillStatusHistory> rows = ArgumentCaptor.forClass(FillStatusHistory.class);
        verify(history, times(3)).save(rows.capture());
        assertThat(rows.getAllValues()).extracting(FillStatusHistory::getToStatus)
                .containsExactly(FillStatus.IN_PROGRESS, FillStatus.READY_FOR_PICKUP, FillStatus.PICKED_UP);
        assertThat(rows.getAllValues()).extracting(FillStatusHistory::getFromStatus)
                .containsExactly(FillStatus.PENDING, FillStatus.IN_PROGRESS, FillStatus.READY_FOR_PICKUP);
    }

    @Test
    void anIllegalMove_isRefused_andNothingHappens() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));

        assertThatThrownBy(() -> service.changeStatus(meera, FILL_ID, move(FillStatus.PICKED_UP, 0)))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("cannot move from PENDING to PICKED_UP");
        verify(fills, never()).saveAndFlush(any());
        verify(history, never()).save(any());
        noEvent();
    }

    @Test
    void aStaleVersion_isAConflict_andNothingHappens() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.IN_PROGRESS, 3)));

        assertThatThrownBy(() -> service.changeStatus(meera, FILL_ID, move(FillStatus.READY_FOR_PICKUP, 2)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("version is now 3");
        verify(fills, never()).saveAndFlush(any());
        verify(history, never()).save(any());
    }

    @Test
    void anotherPharmacy_cannotMoveTheFill() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));

        assertThatThrownBy(() -> service.changeStatus(suresh, FILL_ID, move(FillStatus.IN_PROGRESS, 0)))
                .isInstanceOf(AccessDeniedException.class);
        verify(fills, never()).saveAndFlush(any());
    }

    @Test
    void aPatient_cannotMoveTheirOwnFill() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));

        assertThatThrownBy(() -> service.changeStatus(rohan, FILL_ID, move(FillStatus.IN_PROGRESS, 0)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void outOfStockAndFailed_areAnnounced_withTheReason() {
        FillRecord f = fill(FillStatus.IN_PROGRESS, 1);
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));

        service.changeStatus(meera, FILL_ID, new StatusChangeRequest(FillStatus.OUT_OF_STOCK, 1L, "Waiting for the supplier"));
        assertThat(f.getNotes()).isEqualTo("Waiting for the supplier");

        f.setVersion(2L);
        service.changeStatus(meera, FILL_ID, move(FillStatus.FAILED, 2));

        List<FillStatusChangedEvent> sent = events(2);
        assertThat(sent.get(0).toStatus()).isEqualTo("OUT_OF_STOCK");
        assertThat(sent.get(0).note()).isEqualTo("Waiting for the supplier");
        assertThat(sent.get(1).toStatus()).isEqualTo("FAILED");
        verifyNoMoreInteractions(client);
    }

    @Test
    void ifTheEventCannotBeSaved_theErrorGoesUp_soTheMoveIsRolledBack() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.READY_FOR_PICKUP, 2)));
        theOutboxFails();

        assertThatThrownBy(() -> service.changeStatus(meera, FILL_ID, move(FillStatus.PICKED_UP, 2)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anUnknownFill_isNotFound() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.changeStatus(meera, FILL_ID, move(FillStatus.IN_PROGRESS, 0)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ reading

    @Test
    void aPatientListsOnlyTheirOwnFills() {
        when(fills.findTop100ByPatientIdOrderByRequestedAtDescFillRecordIdDesc(ROHAN)).thenReturn(List.of(fill(FillStatus.PENDING, 0)));

        assertThat(service.list(rohan, null)).hasSize(1);
        verify(fills, never()).findTop100ByPharmacy_PharmacyIdOrderByRequestedAtDescFillRecordIdDesc(any());
    }

    @Test
    void aPharmacyListsItsOwnQueue_optionallyByStatus() {
        when(fills.findTop100ByPharmacy_PharmacyIdOrderByRequestedAtDescFillRecordIdDesc(SAI_KRUPA)).thenReturn(List.of(fill(FillStatus.PENDING, 0)));
        when(fills.findTop100ByPharmacy_PharmacyIdAndFillStatusOrderByRequestedAtDescFillRecordIdDesc(SAI_KRUPA, FillStatus.READY_FOR_PICKUP))
                .thenReturn(List.of());

        assertThat(service.list(meera, null)).hasSize(1);
        assertThat(service.list(meera, FillStatus.READY_FOR_PICKUP)).isEmpty();
    }

    // ------------------------------------------------------------------ fills of one prescription, daily numbers

    @Test
    void listByPrescription_patientSeesOwnOnly_pharmacySeesItsOwnOnly_andStatusStillFilters() {
        FillRecord mine = fill(FillStatus.PENDING, 0);
        FillRecord other = fill(FillStatus.READY_FOR_PICKUP, 1);
        other.setPatientId(PRIYA);
        other.setPharmacy(Pharmacy.builder().pharmacyId(NAMMA).name("Namma").build());
        when(fills.findTop100ByPrescriptionIdOrderByRequestedAtDescFillRecordIdDesc(RX)).thenReturn(List.of(mine, other));

        assertThat(service.list(rohan, null, RX)).hasSize(1);
        assertThat(service.list(priya, null, RX)).hasSize(1);
        assertThat(service.list(meera, null, RX)).hasSize(1);
        assertThat(service.list(suresh, FillStatus.READY_FOR_PICKUP, RX)).hasSize(1);
        assertThat(service.list(meera, FillStatus.READY_FOR_PICKUP, RX)).isEmpty();
        assertThatThrownBy(() -> service.list(new CurrentUser(UUID.randomUUID(), Role.ADMIN, null, null), null, RX))
                .isInstanceOf(AccessDeniedException.class);
    }

    private FillRecord requestedOn(LocalDateTime requested, FillStatus status) {
        return FillRecord.builder().fillRecordId(UUID.randomUUID()).prescriptionId(RX).patientId(ROHAN).medicationName("Dolo 650")
                .pharmacy(saiKrupa).idempotencyKey("k").fillStatus(status).requestedAt(requested).version(0L).build();
    }

    @Test
    void stats_countsPerDay_withZeroDays_andAverages() {
        FillRecord picked = requestedOn(LocalDateTime.of(2026, 11, 25, 9, 0), FillStatus.PICKED_UP);
        picked.setFilledAt(LocalDateTime.of(2026, 11, 25, 11, 0));      // 2 hours to ready
        picked.setPickedUpAt(LocalDateTime.of(2026, 11, 25, 15, 0));    // 6 hours to pickup
        FillRecord ready = requestedOn(LocalDateTime.of(2026, 11, 25, 10, 0), FillStatus.READY_FOR_PICKUP);
        ready.setFilledAt(LocalDateTime.of(2026, 11, 25, 14, 0));       // 4 hours to ready
        FillRecord failed = requestedOn(LocalDateTime.of(2026, 11, 27, 1, 0), FillStatus.FAILED);
        FillRecord cancelled = requestedOn(LocalDateTime.of(2026, 11, 27, 2, 0), FillStatus.CANCELLED);
        when(fills.findByPharmacy_PharmacyIdAndRequestedAtGreaterThanEqualAndRequestedAtLessThan(
                SAI_KRUPA, LocalDateTime.of(2026, 11, 25, 0, 0), LocalDateTime.of(2026, 11, 28, 0, 0)))
                .thenReturn(List.of(picked, ready, failed, cancelled));

        FillStatsResponse stats = service.stats(meera, LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 27));

        assertThat(stats.requested()).isEqualTo(4);
        assertThat(stats.pickedUp()).isEqualTo(1);
        assertThat(stats.failed()).isEqualTo(1);
        assertThat(stats.cancelled()).isEqualTo(1);
        assertThat(stats.averageHoursToReady()).isEqualTo(3.0);
        assertThat(stats.averageHoursToPickup()).isEqualTo(6.0);
        assertThat(stats.days()).hasSize(3);
        assertThat(stats.days().get(0).requested()).isEqualTo(2);
        assertThat(stats.days().get(1).requested()).isEqualTo(0);
        assertThat(stats.days().get(2).failed()).isEqualTo(1);
    }

    @Test
    void stats_withoutDatesIsTheLastSevenDaysEndingToday_andNoFillsGivesNullAverages() {
        FillStatsResponse stats = service.stats(meera, null, null);

        assertThat(stats.to()).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(stats.from()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(stats.days()).hasSize(7);
        assertThat(stats.requested()).isZero();
        assertThat(stats.averageHoursToReady()).isNull();
        assertThat(stats.averageHoursToPickup()).isNull();
    }

    @Test
    void stats_refusesABackwardsRange_aTooLongRange_andNonPharmacies() {
        assertThatThrownBy(() -> service.stats(meera, LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 10)))
                .isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.stats(meera, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("31");
        assertThat(service.stats(meera, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)).days()).hasSize(31);
        assertThatThrownBy(() -> service.stats(rohan, null, null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void getAndHistory_followTheOwnershipRules() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));
        when(history.findByFillRecord_FillRecordIdOrderByHistoryIdAsc(FILL_ID)).thenReturn(List.of(
                FillStatusHistory.builder().toStatus(FillStatus.PENDING).changedBy("user x").build()));

        assertThat(service.get(rohan, FILL_ID).fillRecordId()).isEqualTo(FILL_ID);
        assertThat(service.get(meera, FILL_ID).fillRecordId()).isEqualTo(FILL_ID);
        List<FillHistoryResponse> rows = service.history(rohan, FILL_ID);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).toStatus()).isEqualTo(FillStatus.PENDING);

        assertThatThrownBy(() -> service.get(priya, FILL_ID)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.history(suresh, FILL_ID)).isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ the stale-fill job

    @Test
    void findStaleFillIds_asksForOpenFillsNotMovedForFourteenDays() {
        when(fills.findByFillStatusInAndUpdatedAtBefore(any(), any())).thenReturn(List.of(fill(FillStatus.PENDING, 0)));

        assertThat(service.findStaleFillIds()).containsExactly(FILL_ID);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<FillStatus>> statuses = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(fills).findByFillStatusInAndUpdatedAtBefore(statuses.capture(), cutoff.capture());
        assertThat(statuses.getValue()).containsExactlyInAnyOrder(
                FillStatus.PENDING, FillStatus.IN_PROGRESS, FillStatus.READY_FOR_PICKUP, FillStatus.OUT_OF_STOCK);
        assertThat(cutoff.getValue()).isEqualTo(NOW.minusDays(14));
    }

    @Test
    void aFillLeftReadyForPickup_failsAsNotCollected_andIsAnnounced() {
        FillRecord f = fill(FillStatus.READY_FOR_PICKUP, 2);
        f.setUpdatedAt(NOW.minusDays(15));
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));

        assertThat(service.failStaleFill(FILL_ID)).isTrue();

        assertThat(f.getFillStatus()).isEqualTo(FillStatus.FAILED);
        assertThat(f.getNotes()).isEqualTo("Not collected within 14 days");
        ArgumentCaptor<FillStatusHistory> row = ArgumentCaptor.forClass(FillStatusHistory.class);
        verify(history).save(row.capture());
        assertThat(row.getValue().getChangedBy()).isEqualTo("system");
        assertThat(row.getValue().getFromStatus()).isEqualTo(FillStatus.READY_FOR_PICKUP);
        FillStatusChangedEvent e = events(1).get(0);
        assertThat(e.fromStatus()).isEqualTo("READY_FOR_PICKUP");
        assertThat(e.toStatus()).isEqualTo("FAILED");
        assertThat(e.note()).isEqualTo("Not collected within 14 days");
    }

    @Test
    void anyOtherStaleFill_failsAsNotProcessed() {
        FillRecord f = fill(FillStatus.PENDING, 0);
        f.setUpdatedAt(NOW.minusDays(20));
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));

        assertThat(service.failStaleFill(FILL_ID)).isTrue();
        assertThat(f.getNotes()).isEqualTo("Not processed within 14 days");
    }

    @Test
    void aFillThatMovedMeanwhile_isLeftAlone() {
        FillRecord recent = fill(FillStatus.PENDING, 0);
        recent.setUpdatedAt(NOW.minusDays(2));
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(recent));

        assertThat(service.failStaleFill(FILL_ID)).isFalse();
        assertThat(recent.getFillStatus()).isEqualTo(FillStatus.PENDING);
        noEvent();
    }

    @Test
    void aClosedFill_isLeftAlone() {
        FillRecord done = fill(FillStatus.PICKED_UP, 3);
        done.setUpdatedAt(NOW.minusDays(40));
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(done));

        assertThat(service.failStaleFill(FILL_ID)).isFalse();
        verify(history, never()).save(any());
    }

    @Test
    void ifTheEventCannotBeSaved_theErrorGoesUp_soThatFillIsTriedAgainTomorrow() {
        FillRecord f = fill(FillStatus.PENDING, 0);
        f.setUpdatedAt(NOW.minusDays(20));
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));
        theOutboxFails();

        assertThatThrownBy(() -> service.failStaleFill(FILL_ID)).isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------------ cancel and summary

    @Test
    void aPatientCancelsAPendingRefill_historyIsWritten_andItIsAnnounced() {
        FillRecord f = fill(FillStatus.PENDING, 0);
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));

        FillResponse r = service.cancel(rohan, FILL_ID);

        assertThat(r.fillStatus()).isEqualTo(FillStatus.CANCELLED);
        assertThat(f.getNotes()).isEqualTo("Cancelled by the patient");
        ArgumentCaptor<FillStatusHistory> row = ArgumentCaptor.forClass(FillStatusHistory.class);
        verify(history).save(row.capture());
        assertThat(row.getValue().getFromStatus()).isEqualTo(FillStatus.PENDING);
        assertThat(row.getValue().getToStatus()).isEqualTo(FillStatus.CANCELLED);
        assertThat(row.getValue().getChangedBy()).isEqualTo("user " + rohan.userId());
        FillStatusChangedEvent e = events(1).get(0);
        assertThat(e.fromStatus()).isEqualTo("PENDING");
        assertThat(e.toStatus()).isEqualTo("CANCELLED");
        assertThat(e.note()).isEqualTo("Cancelled by the patient");
    }

    @Test
    void aPatientCanCancelWhileTheFillWaitsForStock() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.OUT_OF_STOCK, 1)));

        assertThat(service.cancel(rohan, FILL_ID).fillStatus()).isEqualTo(FillStatus.CANCELLED);
    }

    @Test
    void aPatientCannotCancelOnceThePharmacyHasStarted() {
        for (FillStatus status : new FillStatus[]{FillStatus.IN_PROGRESS, FillStatus.READY_FOR_PICKUP,
                FillStatus.PICKED_UP, FillStatus.FAILED, FillStatus.CANCELLED}) {
            when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(status, 3)));
            assertThatThrownBy(() -> service.cancel(rohan, FILL_ID))
                    .as("from " + status).isInstanceOf(BusinessRuleViolationException.class);
        }
        noEvent();
        verify(history, never()).save(any());
    }

    @Test
    void aPatientCannotCancelSomeoneElsesFill_andPharmaciesCannotUseThisCall() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));

        assertThatThrownBy(() -> service.cancel(priya, FILL_ID)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.cancel(meera, FILL_ID)).isInstanceOf(AccessDeniedException.class);
        noEvent();
    }

    @Test
    void cancellingAnUnknownFill_isNotFound() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(rohan, FILL_ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void ifTheEventCannotBeSavedAfterACancel_theErrorGoesUp_soTheCancelIsRolledBack() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));
        theOutboxFails();

        assertThatThrownBy(() -> service.cancel(rohan, FILL_ID)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aPharmacyMayAlsoMoveAFillToCancelled_andItIsAnnounced() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));

        service.changeStatus(meera, FILL_ID, move(FillStatus.CANCELLED, 0));

        assertThat(events(1).get(0).toStatus()).isEqualTo("CANCELLED");
    }

    @Test
    void theQueueSummary_countsEachStatus_andOpenIsTheSumOfTheFourOpenOnes() {
        when(fills.countByPharmacy_PharmacyIdAndFillStatus(SAI_KRUPA, FillStatus.PENDING)).thenReturn(3L);
        when(fills.countByPharmacy_PharmacyIdAndFillStatus(SAI_KRUPA, FillStatus.IN_PROGRESS)).thenReturn(2L);
        when(fills.countByPharmacy_PharmacyIdAndFillStatus(SAI_KRUPA, FillStatus.READY_FOR_PICKUP)).thenReturn(1L);
        when(fills.countByPharmacy_PharmacyIdAndFillStatus(SAI_KRUPA, FillStatus.OUT_OF_STOCK)).thenReturn(4L);
        when(fills.countByPharmacy_PharmacyIdAndFillStatus(SAI_KRUPA, FillStatus.PICKED_UP)).thenReturn(10L);
        when(fills.countByPharmacy_PharmacyIdAndFillStatus(SAI_KRUPA, FillStatus.FAILED)).thenReturn(5L);
        when(fills.countByPharmacy_PharmacyIdAndFillStatus(SAI_KRUPA, FillStatus.CANCELLED)).thenReturn(6L);

        FillSummaryResponse r = service.summary(meera);

        assertThat(r.pending()).isEqualTo(3);
        assertThat(r.inProgress()).isEqualTo(2);
        assertThat(r.readyForPickup()).isEqualTo(1);
        assertThat(r.outOfStock()).isEqualTo(4);
        assertThat(r.pickedUp()).isEqualTo(10);
        assertThat(r.failed()).isEqualTo(5);
        assertThat(r.cancelled()).isEqualTo(6);
        assertThat(r.open()).isEqualTo(10);
    }

    @Test
    void theQueueSummary_isForPharmaciesOnly() {
        assertThatThrownBy(() -> service.summary(rohan)).isInstanceOf(AccessDeniedException.class);
    }
}
