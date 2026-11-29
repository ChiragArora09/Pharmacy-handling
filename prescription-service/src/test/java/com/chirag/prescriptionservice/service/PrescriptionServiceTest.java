package com.chirag.prescriptionservice.service;

import com.chirag.prescriptionservice.client.PatientClient;
import com.chirag.prescriptionservice.dto.request.CreatePrescriptionRequest;
import com.chirag.prescriptionservice.dto.request.RecordFillRequest;
import com.chirag.prescriptionservice.dto.response.DuePrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.DueReason;
import com.chirag.prescriptionservice.dto.response.EligibilityReason;
import com.chirag.prescriptionservice.dto.response.FillType;
import com.chirag.prescriptionservice.dto.response.HousekeepingResult;
import com.chirag.prescriptionservice.dto.response.PageResponse;
import com.chirag.prescriptionservice.dto.response.PrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.UpcomingRefillResponse;
import com.chirag.prescriptionservice.dto.response.RefillEligibilityResponse;
import com.chirag.prescriptionservice.entity.Medication;
import com.chirag.prescriptionservice.entity.Prescriber;
import com.chirag.prescriptionservice.entity.Prescription;
import com.chirag.prescriptionservice.exception.BusinessRuleViolationException;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.PatientServiceUnavailableException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.repository.PrescriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// The service is built by hand with mocked repositories, and "today" is fixed, so every test gives
// the same answer on every day.
class PrescriptionServiceTest {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    // Every test runs on Monday 23 November 2026.
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 23);
    private static final Clock CLOCK = Clock.fixed(TODAY.atStartOfDay(INDIA).toInstant(), INDIA);

    private static final UUID RX_ID = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private PrescriptionRepository prescriptionRepository;
    private MedicationService medicationService;
    private PrescriberService prescriberService;
    private PatientClient patientClient;
    private PrescriptionService service;

    private Medication medication;
    private Prescriber prescriber;

    @BeforeEach
    void setUp() {
        prescriptionRepository = mock(PrescriptionRepository.class);
        medicationService = mock(MedicationService.class);
        prescriberService = mock(PrescriberService.class);
        patientClient = mock(PatientClient.class);
        service = new PrescriptionService(prescriptionRepository, medicationService, prescriberService, CLOCK, patientClient);
        // By default the patient exists and is active.
        when(patientClient.find(any(UUID.class))).thenReturn(Optional.of(new PatientClient.PatientStatus(PATIENT_ID, true)));

        medication = Medication.builder().medicationId(14L).productCode("IN-MED-0014").name("Dolo 650")
                .genericName("paracetamol").strength("650 mg").form("tablet").controlled(false)
                .drugKey("paracetamol:650mg:tablet").build();
        prescriber = Prescriber.builder().prescriberId(1L).registrationNumber("MMC/2009/10101")
                .firstName("Anil").lastName("Deshpande").build();

        // Like the real repository, save returns what it was given.
        when(prescriptionRepository.save(any(Prescription.class))).thenAnswer(call -> call.getArgument(0));
    }

    // ------------------------------------------------------------------ helpers

    // An active prescription that was written 120 days ago, never filled.
    private Prescription newPrescription(int refills) {
        return Prescription.builder()
                .prescriptionId(RX_ID).patientId(PATIENT_ID).pharmacyId(PHARMACY_ID)
                .medication(medication).prescriber(prescriber)
                .rxNumber("RX-2026-0001").quantityPrescribed(new BigDecimal("30")).daysSupply(30)
                .refillsAuthorized(refills).refillsRemaining(refills)
                .status(Prescription.Status.ACTIVE)
                .writtenDate(TODAY.minusDays(120)).expirationDate(TODAY.plusDays(240))
                .build();
    }

    // The same prescription after its first fill.
    private Prescription alreadyFilled(int refillsLeft) {
        Prescription rx = newPrescription(3);
        rx.setRefillsRemaining(refillsLeft);
        rx.setLastFilledDate(TODAY.minusDays(30));
        rx.setNextRefillDueDate(TODAY);
        return rx;
    }

    private Prescription stored(Prescription rx) {
        when(prescriptionRepository.findById(RX_ID)).thenReturn(Optional.of(rx));
        return rx;
    }

    // ------------------------------------------------------------------ fills

    @Test
    void firstFill_doesNotUseARefill() {
        stored(newPrescription(3));

        PrescriptionResponse response = service.recordFill(RX_ID, new RecordFillRequest(TODAY.minusDays(1)));

        assertThat(response.refillsRemaining()).isEqualTo(3);
        assertThat(response.lastFilledDate()).isEqualTo(TODAY.minusDays(1));
        assertThat(response.nextRefillDueDate()).isEqualTo(TODAY.minusDays(1).plusDays(30));
        assertThat(response.status()).isEqualTo(Prescription.Status.ACTIVE);
    }

    @Test
    void laterFill_usesOneRefill() {
        stored(alreadyFilled(3));

        PrescriptionResponse response = service.recordFill(RX_ID, new RecordFillRequest(TODAY));

        assertThat(response.refillsRemaining()).isEqualTo(2);
        assertThat(response.nextRefillDueDate()).isEqualTo(TODAY.plusDays(30));
    }

    @Test
    void threeRefillsAllowExactlyFourFills_andTheFifthIsRejected() {
        Prescription rx = stored(newPrescription(3));

        assertThat(service.recordFill(RX_ID, new RecordFillRequest(TODAY.minusDays(90))).refillsRemaining()).isEqualTo(3);
        assertThat(service.recordFill(RX_ID, new RecordFillRequest(TODAY.minusDays(60))).refillsRemaining()).isEqualTo(2);
        assertThat(service.recordFill(RX_ID, new RecordFillRequest(TODAY.minusDays(30))).refillsRemaining()).isEqualTo(1);
        PrescriptionResponse fourth = service.recordFill(RX_ID, new RecordFillRequest(TODAY));
        assertThat(fourth.refillsRemaining()).isEqualTo(0);

        assertThatThrownBy(() -> service.recordFill(RX_ID, new RecordFillRequest(TODAY)))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("No refills remaining");

        verify(prescriptionRepository, times(4)).save(rx);
    }

    @Test
    void lastRefill_leavesThePrescriptionActiveWithZeroLeftAndANextDueDate() {
        stored(alreadyFilled(1));

        PrescriptionResponse response = service.recordFill(RX_ID, new RecordFillRequest(TODAY));

        assertThat(response.status()).isEqualTo(Prescription.Status.ACTIVE);
        assertThat(response.refillsRemaining()).isEqualTo(0);
        assertThat(response.nextRefillDueDate()).isEqualTo(TODAY.plusDays(30));
    }

    @Test
    void prescriptionWithNoRefills_allowsOnlyTheFirstFill() {
        stored(newPrescription(0));

        PrescriptionResponse response = service.recordFill(RX_ID, new RecordFillRequest(TODAY));
        assertThat(response.refillsRemaining()).isEqualTo(0);
        assertThat(response.status()).isEqualTo(Prescription.Status.ACTIVE);

        assertThatThrownBy(() -> service.recordFill(RX_ID, new RecordFillRequest(TODAY)))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("No refills remaining");
    }

    @Test
    void fill_clearsTheOpenRefillFlag() {
        Prescription rx = stored(alreadyFilled(2));
        rx.setRefillRequestedAt(TODAY.minusDays(1));

        PrescriptionResponse response = service.recordFill(RX_ID, new RecordFillRequest(TODAY));

        assertThat(response.refillRequestedAt()).isNull();
    }

    @Test
    void fill_withoutADate_meansToday() {
        stored(newPrescription(3));
        assertThat(service.recordFill(RX_ID, null).lastFilledDate()).isEqualTo(TODAY);

        stored(newPrescription(3));
        assertThat(service.recordFill(RX_ID, new RecordFillRequest(null)).lastFilledDate()).isEqualTo(TODAY);
    }

    @Test
    void fill_onACancelledExpiredOrCompletedPrescription_isRejected() {
        for (Prescription.Status status : List.of(Prescription.Status.CANCELLED,
                Prescription.Status.EXPIRED, Prescription.Status.COMPLETED)) {
            Prescription rx = stored(newPrescription(3));
            rx.setStatus(status);

            assertThatThrownBy(() -> service.recordFill(RX_ID, new RecordFillRequest(TODAY)))
                    .isInstanceOf(BusinessRuleViolationException.class)
                    .hasMessageContaining("status " + status);
        }
        verify(prescriptionRepository, never()).save(any(Prescription.class));
    }

    @Test
    void fill_dateInTheFuture_isRejected() {
        stored(newPrescription(3));

        assertThatThrownBy(() -> service.recordFill(RX_ID, new RecordFillRequest(TODAY.plusDays(1))))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("future");
    }

    @Test
    void fill_dateBeforeTheWrittenDate_isRejected() {
        stored(newPrescription(3));

        assertThatThrownBy(() -> service.recordFill(RX_ID, new RecordFillRequest(TODAY.minusDays(121))))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("written date");
    }

    @Test
    void fill_dateBeforeTheLastFill_isRejected() {
        stored(alreadyFilled(2));

        assertThatThrownBy(() -> service.recordFill(RX_ID, new RecordFillRequest(TODAY.minusDays(31))))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("last fill");
    }

    @Test
    void fill_unknownPrescription_isNotFound() {
        when(prescriptionRepository.findById(RX_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordFill(RX_ID, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ cancel

    @Test
    void cancel_anActivePrescription() {
        Prescription rx = alreadyFilled(2);
        rx.setRefillRequestedAt(TODAY);
        stored(rx);

        PrescriptionResponse response = service.cancel(RX_ID);

        assertThat(response.status()).isEqualTo(Prescription.Status.CANCELLED);
        assertThat(response.nextRefillDueDate()).isNull();
        assertThat(response.refillRequestedAt()).isNull();
    }

    @Test
    void cancel_twice_isFineAndChangesNothing() {
        Prescription rx = stored(newPrescription(3));
        rx.setStatus(Prescription.Status.CANCELLED);

        PrescriptionResponse response = service.cancel(RX_ID);

        assertThat(response.status()).isEqualTo(Prescription.Status.CANCELLED);
        verify(prescriptionRepository, never()).save(any(Prescription.class));
    }

    @Test
    void cancel_anExpiredOrCompletedPrescription_isRejected() {
        for (Prescription.Status status : List.of(Prescription.Status.EXPIRED, Prescription.Status.COMPLETED)) {
            Prescription rx = stored(newPrescription(3));
            rx.setStatus(status);

            assertThatThrownBy(() -> service.cancel(RX_ID))
                    .isInstanceOf(BusinessRuleViolationException.class)
                    .hasMessageContaining("status " + status);
        }
    }

    // ------------------------------------------------------------------ can it be filled now?

    @Test
    void eligibility_firstFill_isOriginal() {
        stored(newPrescription(3));

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isTrue();
        assertThat(answer.reason()).isEqualTo(EligibilityReason.ELIGIBLE);
        assertThat(answer.fillType()).isEqualTo(FillType.ORIGINAL);
        assertThat(answer.patientId()).isEqualTo(PATIENT_ID);
        assertThat(answer.pharmacyId()).isEqualTo(PHARMACY_ID);
        assertThat(answer.medication().drugKey()).isEqualTo("paracetamol:650mg:tablet");
        assertThat(answer.refillsRemaining()).isEqualTo(3);
    }

    @Test
    void eligibility_laterFill_isRefill() {
        stored(alreadyFilled(2));

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isTrue();
        assertThat(answer.fillType()).isEqualTo(FillType.REFILL);
    }

    @Test
    void eligibility_prescriptionWithNoRefills_canStillHaveItsFirstFill() {
        stored(newPrescription(0));

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isTrue();
        assertThat(answer.fillType()).isEqualTo(FillType.ORIGINAL);
    }

    @Test
    void eligibility_cancelled() {
        stored(newPrescription(3)).setStatus(Prescription.Status.CANCELLED);

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(EligibilityReason.CANCELLED);
        assertThat(answer.fillType()).isNull();
        assertThat(answer.message()).isNotBlank();
    }

    @Test
    void eligibility_completed() {
        stored(newPrescription(3)).setStatus(Prescription.Status.COMPLETED);

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(EligibilityReason.COMPLETED);
    }

    @Test
    void eligibility_expiredByStatus() {
        stored(newPrescription(3)).setStatus(Prescription.Status.EXPIRED);

        assertThat(service.checkRefillEligibility(RX_ID).reason()).isEqualTo(EligibilityReason.EXPIRED);
    }

    @Test
    void eligibility_expiredByDate_evenBeforeTheDailyJobHasRun() {
        stored(newPrescription(3)).setExpirationDate(TODAY.minusDays(1));

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(EligibilityReason.EXPIRED);
        assertThat(answer.message()).contains("new prescription");
    }

    @Test
    void eligibility_onTheExpirationDayItself_isStillAllowed() {
        stored(newPrescription(3)).setExpirationDate(TODAY);

        assertThat(service.checkRefillEligibility(RX_ID).eligible()).isTrue();
    }

    @Test
    void eligibility_noPrescriptionExpirationDate_neverExpires() {
        stored(newPrescription(3)).setExpirationDate(null);

        assertThat(service.checkRefillEligibility(RX_ID).eligible()).isTrue();
    }

    @Test
    void eligibility_noFillsLeft() {
        stored(alreadyFilled(0));

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(EligibilityReason.NO_FILLS_LEFT);
        assertThat(answer.message()).contains("new prescription");
        assertThat(answer.refillsRemaining()).isEqualTo(0);
    }

    @Test
    void eligibility_refillAlreadyRequested() {
        stored(alreadyFilled(2)).setRefillRequestedAt(TODAY.minusDays(1));

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(EligibilityReason.REFILL_ALREADY_REQUESTED);
    }

    @Test
    void eligibility_aFinishedStatusIsReportedBeforeADateProblem() {
        Prescription rx = stored(newPrescription(3));
        rx.setStatus(Prescription.Status.COMPLETED);
        rx.setExpirationDate(TODAY.minusDays(5));

        assertThat(service.checkRefillEligibility(RX_ID).reason()).isEqualTo(EligibilityReason.COMPLETED);
    }

    @Test
    void eligibility_unknownPrescription_isNotFound() {
        when(prescriptionRepository.findById(RX_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkRefillEligibility(RX_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ the due list

    @Test
    void due_marksEachRowRefillDueOrRenewalNeeded() {
        Prescription withRefills = alreadyFilled(2);
        Prescription noRefills = alreadyFilled(0);
        noRefills.setPrescriptionId(UUID.fromString("b0000000-0000-4000-8000-000000000002"));
        noRefills.setRxNumber("RX-2026-0002");
        LocalDate from = TODAY.minusDays(14);
        LocalDate to = TODAY.plusDays(7);
        when(prescriptionRepository.findByStatusAndRefillRequestedAtIsNullAndNextRefillDueDateBetween(
                any(Prescription.Status.class), any(LocalDate.class), any(LocalDate.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(withRefills, noRefills), PageRequest.of(0, 50), 2));

        PageResponse<DuePrescriptionResponse> page = service.findDue(from, to, 0, 50);

        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).reason()).isEqualTo(DueReason.REFILL_DUE);
        assertThat(page.content().get(0).refillsRemaining()).isEqualTo(2);
        assertThat(page.content().get(1).reason()).isEqualTo(DueReason.RENEWAL_NEEDED);
        assertThat(page.content().get(1).rxNumber()).isEqualTo("RX-2026-0002");
        assertThat(page.content().get(0).medication().drugKey()).isEqualTo("paracetamol:650mg:tablet");
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.last()).isTrue();

        // Only ACTIVE prescriptions, for exactly the dates asked, sorted by due date and then Rx number.
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(prescriptionRepository).findByStatusAndRefillRequestedAtIsNullAndNextRefillDueDateBetween(
                eq(Prescription.Status.ACTIVE), eq(from), eq(to), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(0);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
        assertThat(pageable.getValue().getSort().toString()).contains("nextRefillDueDate").contains("rxNumber");
    }

    @Test
    void due_anExpiredPrescription_needsARenewalEvenIfRefillsAreLeft() {
        Prescription expired = alreadyFilled(2);
        expired.setExpirationDate(TODAY.minusDays(1));
        when(prescriptionRepository.findByStatusAndRefillRequestedAtIsNullAndNextRefillDueDateBetween(
                any(Prescription.Status.class), any(LocalDate.class), any(LocalDate.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(expired), PageRequest.of(0, 50), 1));

        PageResponse<DuePrescriptionResponse> page = service.findDue(TODAY.minusDays(14), TODAY.plusDays(7), 0, 50);

        assertThat(page.content().get(0).reason()).isEqualTo(DueReason.RENEWAL_NEEDED);
    }

    @Test
    void due_keepsThePageAndSizeInsideSafeLimits() {
        when(prescriptionRepository.findByStatusAndRefillRequestedAtIsNullAndNextRefillDueDateBetween(
                any(Prescription.Status.class), any(LocalDate.class), any(LocalDate.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 1), 0));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        service.findDue(TODAY, TODAY, -3, 100000);
        service.findDue(TODAY, TODAY, 2, 0);

        verify(prescriptionRepository, times(2))
                .findByStatusAndRefillRequestedAtIsNullAndNextRefillDueDateBetween(
                        any(Prescription.Status.class), any(LocalDate.class), any(LocalDate.class), pageable.capture());
        assertThat(pageable.getAllValues().get(0).getPageNumber()).isEqualTo(0);
        assertThat(pageable.getAllValues().get(0).getPageSize()).isEqualTo(100);
        assertThat(pageable.getAllValues().get(1).getPageNumber()).isEqualTo(2);
        assertThat(pageable.getAllValues().get(1).getPageSize()).isEqualTo(1);
    }

    @Test
    void due_fromAfterTo_isRejected() {
        assertThatThrownBy(() -> service.findDue(TODAY, TODAY.minusDays(1), 0, 50))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("'from'");
    }

    // ------------------------------------------------------------------ the daily job

    @Test
    void dailyJob_closesExpiredFirstAndThenCompleted_andReturnsTheCounts() {
        when(prescriptionRepository.markExpired(Prescription.Status.ACTIVE, Prescription.Status.EXPIRED, TODAY))
                .thenReturn(2);
        when(prescriptionRepository.markCompleted(Prescription.Status.ACTIVE, Prescription.Status.COMPLETED, TODAY.minusDays(14)))
                .thenReturn(3);

        HousekeepingResult result = service.closeFinishedPrescriptions();

        assertThat(result.expired()).isEqualTo(2);
        assertThat(result.completed()).isEqualTo(3);
        InOrder order = inOrder(prescriptionRepository);
        order.verify(prescriptionRepository).markExpired(Prescription.Status.ACTIVE, Prescription.Status.EXPIRED, TODAY);
        order.verify(prescriptionRepository).markCompleted(Prescription.Status.ACTIVE, Prescription.Status.COMPLETED, TODAY.minusDays(14));
    }

    // ------------------------------------------------------------------ create

    private CreatePrescriptionRequest request(String rxNumber, LocalDate written, LocalDate expires) {
        return new CreatePrescriptionRequest(PATIENT_ID, 14L, 1L, rxNumber,
                new BigDecimal("30"), 30, 3, written, expires);
    }

    private void medicationAndDoctorExist() {
        when(medicationService.findEntityById(14L)).thenReturn(medication);
        when(prescriberService.findEntityById(1L)).thenReturn(prescriber);
    }

    @Test
    void create_startsActiveWithAllRefillsLeft() {
        medicationAndDoctorExist();

        PrescriptionResponse response = service.create(request("  RX-2026-0100 ", TODAY.minusDays(2), TODAY.plusDays(360)), PHARMACY_ID);

        ArgumentCaptor<Prescription> saved = ArgumentCaptor.forClass(Prescription.class);
        verify(prescriptionRepository).save(saved.capture());
        assertThat(saved.getValue().getRxNumber()).isEqualTo("RX-2026-0100");
        assertThat(saved.getValue().getPatientId()).isEqualTo(PATIENT_ID);
        assertThat(saved.getValue().getPharmacyId()).isEqualTo(PHARMACY_ID);
        assertThat(saved.getValue().getStatus()).isEqualTo(Prescription.Status.ACTIVE);
        assertThat(saved.getValue().getRefillsAuthorized()).isEqualTo(3);
        assertThat(saved.getValue().getRefillsRemaining()).isEqualTo(3);
        assertThat(saved.getValue().getLastFilledDate()).isNull();
        assertThat(response.medication().name()).isEqualTo("Dolo 650");
        assertThat(response.prescriber().registrationNumber()).isEqualTo("MMC/2009/10101");
    }

    @Test
    void create_withATakenRxNumber_isAConflict() {
        when(prescriptionRepository.existsByRxNumber("RX-2026-0100")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request("RX-2026-0100", TODAY, null), PHARMACY_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("RX-2026-0100");
        verify(prescriptionRepository, never()).save(any(Prescription.class));
    }

    @Test
    void create_withAnUnknownMedication_isNotFound() {
        when(medicationService.findEntityById(14L)).thenThrow(new ResourceNotFoundException("Medication not found: 14"));

        assertThatThrownBy(() -> service.create(request("RX-2026-0100", TODAY, null), PHARMACY_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Medication");
    }

    @Test
    void create_expirationBeforeWrittenDate_isRejected() {
        assertThatThrownBy(() -> service.create(request("RX-2026-0100", TODAY, TODAY.minusDays(1)), PHARMACY_ID))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("expiration date");
    }

    // ------------------------------------------------------------------ the patient must exist and be active

    @Test
    void create_forAPatientThatDoesNotExist_isRejected_andNothingIsSaved() {
        when(patientClient.find(PATIENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request("RX-2026-0100", TODAY, null), PHARMACY_ID))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("No patient found");
        verify(prescriptionRepository, never()).save(any());
    }

    @Test
    void create_forADeactivatedPatient_isRejected() {
        when(patientClient.find(PATIENT_ID)).thenReturn(Optional.of(new PatientClient.PatientStatus(PATIENT_ID, false)));

        assertThatThrownBy(() -> service.create(request("RX-2026-0100", TODAY, null), PHARMACY_ID))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("not active");
        verify(prescriptionRepository, never()).save(any());
    }

    @Test
    void create_whenPatientServiceIsDown_theErrorGoesUp_andNothingIsSaved() {
        when(patientClient.find(PATIENT_ID)).thenThrow(new PatientServiceUnavailableException("down"));

        assertThatThrownBy(() -> service.create(request("RX-2026-0100", TODAY, null), PHARMACY_ID))
                .isInstanceOf(PatientServiceUnavailableException.class);
        verify(prescriptionRepository, never()).save(any());
    }

    @Test
    void create_writtenInTheFuture_isRejected() {
        assertThatThrownBy(() -> service.create(request("RX-2026-0100", TODAY.plusDays(1), null), PHARMACY_ID))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("written date");
    }

    @Test
    void create_alreadyExpired_isAllowed_soTheExpiredCaseCanBeTried() {
        medicationAndDoctorExist();

        PrescriptionResponse response = service.create(request("RX-2026-0101", TODAY.minusDays(400), TODAY.minusDays(35)), PHARMACY_ID);

        assertThat(response.status()).isEqualTo(Prescription.Status.ACTIVE);
        assertThat(response.expirationDate()).isEqualTo(TODAY.minusDays(35));
    }

    // ------------------------------------------------------------------ read

    @Test
    void getByPatient_returnsTheMappedList() {
        when(prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(PATIENT_ID))
                .thenReturn(List.of(newPrescription(3)));

        List<PrescriptionResponse> list = service.getByPatient(PATIENT_ID);

        assertThat(list).hasSize(1);
        assertThat(list.get(0).rxNumber()).isEqualTo("RX-2026-0001");
        assertThat(list.get(0).medication().productCode()).isEqualTo("IN-MED-0014");
    }

    @Test
    void getByPatientAtPharmacy_asksOnlyForThatPharmacy() {
        when(prescriptionRepository.findByPatientIdAndPharmacyIdOrderByWrittenDateDesc(PATIENT_ID, PHARMACY_ID))
                .thenReturn(List.of(newPrescription(3)));

        List<PrescriptionResponse> list = service.getByPatientAtPharmacy(PATIENT_ID, PHARMACY_ID);

        assertThat(list).hasSize(1);
        assertThat(list.get(0).pharmacyId()).isEqualTo(PHARMACY_ID);
        verify(prescriptionRepository, never()).findByPatientIdOrderByWrittenDateDesc(any(UUID.class));
    }

    @Test
    void getByPatientAtPharmacy_withNothingHeldThere_isAnEmptyList() {
        UUID otherPharmacy = UUID.fromString("10000000-0000-4000-8000-000000000007");
        when(prescriptionRepository.findByPatientIdAndPharmacyIdOrderByWrittenDateDesc(PATIENT_ID, otherPharmacy))
                .thenReturn(List.of());

        assertThat(service.getByPatientAtPharmacy(PATIENT_ID, otherPharmacy)).isEmpty();
    }

    // ------------------------------------------------------------------ reminders (called by pharmacy-service)

    @Test
    void pauseReminders_marksTheRefillAsRequestedToday() {
        Prescription rx = stored(alreadyFilled(2));

        PrescriptionResponse response = service.pauseReminders(RX_ID);

        assertThat(rx.getRefillRequestedAt()).isEqualTo(TODAY);
        assertThat(response.refillRequestedAt()).isEqualTo(TODAY);
    }

    @Test
    void pauseReminders_calledTwice_keepsTheFirstDate_andSavesOnce() {
        Prescription rx = stored(alreadyFilled(2));
        rx.setRefillRequestedAt(TODAY.minusDays(2));

        service.pauseReminders(RX_ID);

        assertThat(rx.getRefillRequestedAt()).isEqualTo(TODAY.minusDays(2));
        verify(prescriptionRepository, never()).save(any(Prescription.class));
    }

    @Test
    void pauseReminders_onAFinishedPrescription_isRefused() {
        Prescription rx = stored(alreadyFilled(2));
        rx.setStatus(Prescription.Status.CANCELLED);

        assertThatThrownBy(() -> service.pauseReminders(RX_ID))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("CANCELLED");
    }

    @Test
    void resumeReminders_clearsTheFlag_andIsHarmlessTwice() {
        Prescription rx = stored(alreadyFilled(2));
        rx.setRefillRequestedAt(TODAY);

        service.resumeReminders(RX_ID);
        assertThat(rx.getRefillRequestedAt()).isNull();

        service.resumeReminders(RX_ID);
        assertThat(rx.getRefillRequestedAt()).isNull();
    }

    @Test
    void pauseAndResume_forAnUnknownPrescription_areNotFound() {
        when(prescriptionRepository.findById(RX_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.pauseReminders(RX_ID)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.resumeReminders(RX_ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aPausedPrescription_isNotEligibleForASecondRefill() {
        stored(alreadyFilled(2));
        service.pauseReminders(RX_ID);

        RefillEligibilityResponse answer = service.checkRefillEligibility(RX_ID);

        assertThat(answer.eligible()).isFalse();
        assertThat(answer.reason()).isEqualTo(EligibilityReason.REFILL_ALREADY_REQUESTED);
    }

    // ------------------------------------------------------------------ upcoming refills (the patient's dashboard)

    private Prescription withDue(String rxNumber, int daysFromToday, int refillsLeft) {
        Prescription rx = alreadyFilled(refillsLeft);
        rx.setRxNumber(rxNumber);
        rx.setNextRefillDueDate(TODAY.plusDays(daysFromToday));
        return rx;
    }

    @Test
    void upcoming_listsOverdueAndDueSoonFirst_withDaysLeftAndAState() {
        Prescription overdue = withDue("RX-A", -4, 2);
        Prescription soon = withDue("RX-B", 2, 2);
        Prescription later = withDue("RX-C", 20, 2);
        Prescription tooFar = withDue("RX-D", 90, 2);
        when(prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(PATIENT_ID))
                .thenReturn(List.of(later, tooFar, soon, overdue));

        List<UpcomingRefillResponse> r = service.upcomingRefills(PATIENT_ID, 30);

        assertThat(r).extracting(UpcomingRefillResponse::rxNumber).containsExactly("RX-A", "RX-B", "RX-C");
        assertThat(r).extracting(UpcomingRefillResponse::daysLeft).containsExactly(-4, 2, 20);
        assertThat(r).extracting(UpcomingRefillResponse::state).containsExactly(
                UpcomingRefillResponse.State.OVERDUE, UpcomingRefillResponse.State.DUE_SOON, UpcomingRefillResponse.State.UPCOMING);
        assertThat(r.get(1).canRequestRefill()).isTrue();
        assertThat(r.get(1).refillOpen()).isFalse();
    }

    @Test
    void upcoming_aPrescriptionNeverFilled_showsAsAwaitingItsFirstFill_lastInTheList() {
        Prescription fresh = newPrescription(3);
        fresh.setRxNumber("RX-NEW");
        Prescription soon = withDue("RX-B", 5, 2);
        when(prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(PATIENT_ID)).thenReturn(List.of(fresh, soon));

        List<UpcomingRefillResponse> r = service.upcomingRefills(PATIENT_ID, 30);

        assertThat(r).extracting(UpcomingRefillResponse::rxNumber).containsExactly("RX-B", "RX-NEW");
        assertThat(r.get(1).state()).isEqualTo(UpcomingRefillResponse.State.AWAITING_FIRST_FILL);
        assertThat(r.get(1).daysLeft()).isNull();
        assertThat(r.get(1).canRequestRefill()).isTrue();
    }

    @Test
    void upcoming_aRefillThatIsOpen_isMarked_andCannotBeRequestedAgain() {
        Prescription open = withDue("RX-OPEN", -1, 2);
        open.setRefillRequestedAt(TODAY.minusDays(1));
        when(prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(PATIENT_ID)).thenReturn(List.of(open));

        UpcomingRefillResponse r = service.upcomingRefills(PATIENT_ID, 30).get(0);

        assertThat(r.refillOpen()).isTrue();
        assertThat(r.canRequestRefill()).isFalse();
        assertThat(r.message()).contains("already requested");
    }

    @Test
    void upcoming_noRefillsLeft_saysSo() {
        Prescription done = withDue("RX-END", 1, 0);
        when(prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(PATIENT_ID)).thenReturn(List.of(done));

        UpcomingRefillResponse r = service.upcomingRefills(PATIENT_ID, 30).get(0);

        assertThat(r.canRequestRefill()).isFalse();
        assertThat(r.message()).contains("No refills are left");
    }

    @Test
    void upcoming_leavesOutPrescriptionsThatAreNotActive() {
        Prescription cancelled = withDue("RX-X", 1, 2);
        cancelled.setStatus(Prescription.Status.CANCELLED);
        when(prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(PATIENT_ID)).thenReturn(List.of(cancelled));

        assertThat(service.upcomingRefills(PATIENT_ID, 30)).isEmpty();
    }

    @Test
    void upcoming_dueSoonMeansThreeDaysOrLess() {
        when(prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(PATIENT_ID))
                .thenReturn(List.of(withDue("RX-3", 3, 1), withDue("RX-4", 4, 1), withDue("RX-0", 0, 1)));

        List<UpcomingRefillResponse> r = service.upcomingRefills(PATIENT_ID, 30);

        assertThat(r).extracting(UpcomingRefillResponse::state).containsExactly(
                UpcomingRefillResponse.State.DUE_SOON, UpcomingRefillResponse.State.DUE_SOON, UpcomingRefillResponse.State.UPCOMING);
    }

    @Test
    void upcoming_theDaysWindowMustBeSensible() {
        assertThatThrownBy(() -> service.upcomingRefills(PATIENT_ID, 0)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.upcomingRefills(PATIENT_ID, 366)).isInstanceOf(BusinessRuleViolationException.class);
    }
}
