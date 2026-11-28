package com.chirag.pharmacyservice.service;

import com.chirag.common.security.CurrentUser;
import com.chirag.common.security.Role;
import com.chirag.pharmacyservice.client.Eligibility;
import com.chirag.pharmacyservice.client.PrescriptionClient;
import com.chirag.pharmacyservice.dto.request.StatusChangeRequest;
import com.chirag.pharmacyservice.dto.response.FillHistoryResponse;
import com.chirag.pharmacyservice.dto.response.FillResponse;
import com.chirag.pharmacyservice.entity.FillRecord;
import com.chirag.pharmacyservice.entity.FillRecord.FillStatus;
import com.chirag.pharmacyservice.entity.FillStatusHistory;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.exception.ConflictException;
import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import com.chirag.pharmacyservice.exception.ResourceNotFoundException;
import com.chirag.pharmacyservice.repository.FillRecordRepository;
import com.chirag.pharmacyservice.repository.FillStatusHistoryRepository;
import com.chirag.pharmacyservice.repository.PharmacyRepository;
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
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new FillService(fills, history, pharmacies, client, clock, 14);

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

    // ------------------------------------------------------------------ refill requests

    @Test
    void requestRefill_createsAPendingFillAtTheHomePharmacy_andPausesReminders() {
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

        verify(client).pauseReminders(RX);
    }

    @Test
    void requestRefill_withTheSameKeyAgain_returnsTheFirstFill_andDoesNothingElse() {
        when(fills.findByPatientIdAndIdempotencyKey(ROHAN, "tap-001")).thenReturn(Optional.of(fill(FillStatus.PENDING, 0)));

        FillService.RefillResult result = service.requestRefill(rohan, RX, "tap-001");

        assertThat(result.created()).isFalse();
        assertThat(result.fill().fillRecordId()).isEqualTo(FILL_ID);
        verify(client, never()).checkEligibility(any());
        verify(client, never()).pauseReminders(any());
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
        verify(client, never()).pauseReminders(any());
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
    void requestRefill_ifPausingFails_theErrorGoesUp_soTheTransactionRollsBack() {
        when(client.checkEligibility(RX)).thenReturn(eligible("REFILL"));
        doThrow(new PrescriptionServiceUnavailableException("down")).when(client).pauseReminders(RX);

        assertThatThrownBy(() -> service.requestRefill(rohan, RX, "tap-005"))
                .isInstanceOf(PrescriptionServiceUnavailableException.class);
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
    void startOriginal_createsAPendingFill_andPausesReminders() {
        when(client.checkEligibility(RX)).thenReturn(eligible("ORIGINAL"));

        FillResponse r = service.startOriginal(meera, RX);

        assertThat(r.fillStatus()).isEqualTo(FillStatus.PENDING);
        ArgumentCaptor<FillRecord> saved = ArgumentCaptor.forClass(FillRecord.class);
        verify(fills).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getIdempotencyKey()).startsWith("ORIG-").hasSizeLessThanOrEqualTo(64);
        verify(client).pauseReminders(RX);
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
        verify(client, never()).recordFill(any(), any());

        f.setVersion(2L);
        FillResponse done = service.changeStatus(meera, FILL_ID, move(FillStatus.PICKED_UP, 2));
        assertThat(done.fillStatus()).isEqualTo(FillStatus.PICKED_UP);
        assertThat(f.getPickedUpAt()).isEqualTo(NOW);
        verify(client).recordFill(RX, LocalDate.of(2026, 11, 27));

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
        verify(client, never()).recordFill(any(), any());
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
    void failed_letsRemindersResume_andOutOfStockTellsNobody() {
        FillRecord f = fill(FillStatus.IN_PROGRESS, 1);
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));

        service.changeStatus(meera, FILL_ID, new StatusChangeRequest(FillStatus.OUT_OF_STOCK, 1L, "Waiting for the supplier"));
        assertThat(f.getNotes()).isEqualTo("Waiting for the supplier");
        verifyNoMoreInteractions(client);

        f.setVersion(2L);
        service.changeStatus(meera, FILL_ID, move(FillStatus.FAILED, 2));
        verify(client).resumeReminders(RX);
    }

    @Test
    void ifPrescriptionServiceCannotRecordThePickup_theErrorGoesUp_soTheMoveIsRolledBack() {
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(fill(FillStatus.READY_FOR_PICKUP, 2)));
        doThrow(new PrescriptionServiceUnavailableException("down")).when(client).recordFill(any(), any());

        assertThatThrownBy(() -> service.changeStatus(meera, FILL_ID, move(FillStatus.PICKED_UP, 2)))
                .isInstanceOf(PrescriptionServiceUnavailableException.class);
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
    void aFillLeftReadyForPickup_failsAsNotCollected_andRemindersResume() {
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
        verify(client).resumeReminders(RX);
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
        verify(client, never()).resumeReminders(any());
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
    void ifRemindersCannotBeResumed_theErrorGoesUp_soThatFillIsTriedAgainTomorrow() {
        FillRecord f = fill(FillStatus.PENDING, 0);
        f.setUpdatedAt(NOW.minusDays(20));
        when(fills.findById(FILL_ID)).thenReturn(Optional.of(f));
        doThrow(new PrescriptionServiceUnavailableException("down")).when(client).resumeReminders(RX);

        assertThatThrownBy(() -> service.failStaleFill(FILL_ID)).isInstanceOf(PrescriptionServiceUnavailableException.class);
    }
}
