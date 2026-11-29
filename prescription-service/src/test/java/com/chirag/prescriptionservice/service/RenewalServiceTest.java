package com.chirag.prescriptionservice.service;

import com.chirag.common.security.CurrentUser;
import com.chirag.common.security.Role;
import com.chirag.prescriptionservice.dto.request.CreatePrescriptionRequest;
import com.chirag.prescriptionservice.dto.request.CreateRenewalRequest;
import com.chirag.prescriptionservice.dto.request.RenewalDecisionRequest;
import com.chirag.prescriptionservice.dto.request.RenewalDecisionRequest.Decision;
import com.chirag.prescriptionservice.dto.response.EligibilityReason;
import com.chirag.prescriptionservice.dto.response.PrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.RefillEligibilityResponse;
import com.chirag.prescriptionservice.dto.response.RenewalResponse;
import com.chirag.prescriptionservice.entity.Medication;
import com.chirag.prescriptionservice.entity.Prescriber;
import com.chirag.prescriptionservice.entity.Prescription;
import com.chirag.prescriptionservice.entity.RenewalRequest;
import com.chirag.prescriptionservice.entity.RenewalRequest.Status;
import com.chirag.prescriptionservice.exception.BusinessRuleViolationException;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.PatientServiceUnavailableException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.repository.PrescriptionRepository;
import com.chirag.prescriptionservice.repository.RenewalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Built by hand with mocks; "today" is fixed. No Spring, no database.
class RenewalServiceTest {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 23);
    private static final Clock CLOCK = Clock.fixed(TODAY.atStartOfDay(INDIA).toInstant(), INDIA);

    private static final UUID RX_ID = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID NEW_RX_ID = UUID.fromString("b0000000-0000-4000-8000-000000000002");
    private static final UUID RENEWAL_ID = UUID.fromString("c0000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID NAMMA = UUID.fromString("10000000-0000-4000-8000-000000000007");

    private RenewalRepository renewalRepository;
    private PrescriptionRepository prescriptionRepository;
    private PrescriptionService prescriptionService;
    private RenewalService service;
    private Prescription rx;

    private static CurrentUser patient(UUID id) {
        return new CurrentUser(UUID.randomUUID(), Role.PATIENT, id, null);
    }

    private static CurrentUser pharmacy(UUID id) {
        return new CurrentUser(UUID.randomUUID(), Role.PHARMACY, null, id);
    }

    @BeforeEach
    void setUp() {
        renewalRepository = mock(RenewalRepository.class);
        prescriptionRepository = mock(PrescriptionRepository.class);
        prescriptionService = mock(PrescriptionService.class);
        service = new RenewalService(renewalRepository, prescriptionRepository, prescriptionService, CLOCK);

        Medication medication = Medication.builder().medicationId(14L).name("Dolo 650").genericName("paracetamol")
                .strength("650 mg").form("tablet").build();
        Prescriber prescriber = Prescriber.builder().prescriberId(1L).registrationNumber("MMC/2009/10101")
                .firstName("Anil").lastName("Deshpande").build();
        rx = Prescription.builder().prescriptionId(RX_ID).patientId(ROHAN).pharmacyId(SAI_KRUPA)
                .medication(medication).prescriber(prescriber).rxNumber("RX-2026-0001")
                .quantityPrescribed(new BigDecimal("30")).daysSupply(30)
                .refillsAuthorized(3).refillsRemaining(0).status(Prescription.Status.ACTIVE)
                .writtenDate(TODAY.minusDays(200)).build();
        when(prescriptionRepository.findById(RX_ID)).thenReturn(Optional.of(rx));
        when(renewalRepository.saveAndFlush(any(RenewalRequest.class))).thenAnswer(c -> c.getArgument(0));
        eligibility(false, EligibilityReason.NO_FILLS_LEFT);
    }

    private void eligibility(boolean eligible, EligibilityReason reason) {
        when(prescriptionService.checkRefillEligibility(RX_ID)).thenReturn(new RefillEligibilityResponse(
                RX_ID, eligible, reason, "message for " + reason, null, ROHAN, SAI_KRUPA, null, 0));
    }

    private RenewalRequest pending() {
        RenewalRequest r = RenewalRequest.builder().renewalId(RENEWAL_ID).prescriptionId(RX_ID).patientId(ROHAN)
                .pharmacyId(SAI_KRUPA).status(Status.PENDING).requestedAt(LocalDateTime.of(2026, 11, 20, 9, 0))
                .version(0L).build();
        when(renewalRepository.findById(RENEWAL_ID)).thenReturn(Optional.of(r));
        return r;
    }

    // ------------------------------------------------------------------ request

    @Test
    void request_createsPendingRequestAtTheHomePharmacy() {
        RenewalResponse response = service.request(patient(ROHAN), new CreateRenewalRequest(RX_ID, "  Please renew  "));

        assertThat(response.status()).isEqualTo(Status.PENDING);
        assertThat(response.pharmacyId()).isEqualTo(SAI_KRUPA);
        assertThat(response.patientId()).isEqualTo(ROHAN);
        assertThat(response.patientNote()).isEqualTo("Please renew");
        assertThat(response.rxNumber()).isEqualTo("RX-2026-0001");
        assertThat(response.medicationName()).isEqualTo("Dolo 650");
    }

    @Test
    void request_isAllowedForExpiredAndCompleted() {
        eligibility(false, EligibilityReason.EXPIRED);
        assertThat(service.request(patient(ROHAN), new CreateRenewalRequest(RX_ID, null)).status()).isEqualTo(Status.PENDING);
        eligibility(false, EligibilityReason.COMPLETED);
        assertThat(service.request(patient(ROHAN), new CreateRenewalRequest(RX_ID, null)).status()).isEqualTo(Status.PENDING);
    }

    @Test
    void request_refusedWhenARefillIsStillPossible() {
        eligibility(true, EligibilityReason.ELIGIBLE);

        assertThatThrownBy(() -> service.request(patient(ROHAN), new CreateRenewalRequest(RX_ID, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("refill instead");
        verify(renewalRepository, never()).saveAndFlush(any());
    }

    @Test
    void request_refusedWhenCancelledOrAlreadyRequested_withTheEligibilityMessage() {
        eligibility(false, EligibilityReason.CANCELLED);

        assertThatThrownBy(() -> service.request(patient(ROHAN), new CreateRenewalRequest(RX_ID, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessage("message for CANCELLED");
    }

    @Test
    void request_secondPendingRequestIsAConflict() {
        when(renewalRepository.existsByPrescriptionIdAndStatus(RX_ID, Status.PENDING)).thenReturn(true);

        assertThatThrownBy(() -> service.request(patient(ROHAN), new CreateRenewalRequest(RX_ID, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void request_someoneElsesPrescriptionLooksLikeItDoesNotExist() {
        assertThatThrownBy(() -> service.request(patient(PRIYA), new CreateRenewalRequest(RX_ID, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void request_onlyForPatients() {
        assertThatThrownBy(() -> service.request(pharmacy(SAI_KRUPA), new CreateRenewalRequest(RX_ID, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ------------------------------------------------------------------ cancel

    @Test
    void cancel_ownPendingRequest() {
        RenewalRequest r = pending();

        RenewalResponse response = service.cancel(patient(ROHAN), RENEWAL_ID);

        assertThat(response.status()).isEqualTo(Status.CANCELLED);
        assertThat(r.getDecidedAt()).isNotNull();
    }

    @Test
    void cancel_notSomeoneElses() {
        pending();

        assertThatThrownBy(() -> service.cancel(patient(PRIYA), RENEWAL_ID)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void cancel_onlyWhilePending() {
        pending().setStatus(Status.APPROVED);

        assertThatThrownBy(() -> service.cancel(patient(ROHAN), RENEWAL_ID))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("APPROVED");
    }

    // ------------------------------------------------------------------ decide

    @Test
    void approve_writesANewPrescriptionCopiedFromTheOldOne() {
        RenewalRequest r = pending();
        when(prescriptionService.create(any(CreatePrescriptionRequest.class), eq(SAI_KRUPA)))
                .thenReturn(new PrescriptionResponse(NEW_RX_ID, ROHAN, SAI_KRUPA, null, null, "RX-2026-0099",
                        new BigDecimal("30"), 30, 3, 3, null, null, null, Prescription.Status.ACTIVE, TODAY, null));

        RenewalResponse response = service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.APPROVE, 0L, "Renewed", " RX-2026-0099 ", null, null));

        assertThat(response.status()).isEqualTo(Status.APPROVED);
        assertThat(response.newPrescriptionId()).isEqualTo(NEW_RX_ID);
        assertThat(r.getDecidedBy()).startsWith("user ");
        ArgumentCaptor<CreatePrescriptionRequest> sent = ArgumentCaptor.forClass(CreatePrescriptionRequest.class);
        verify(prescriptionService).create(sent.capture(), eq(SAI_KRUPA));
        CreatePrescriptionRequest copy = sent.getValue();
        assertThat(copy.patientId()).isEqualTo(ROHAN);
        assertThat(copy.medicationId()).isEqualTo(14L);
        assertThat(copy.prescriberId()).isEqualTo(1L);
        assertThat(copy.rxNumber()).isEqualTo("RX-2026-0099");
        assertThat(copy.refillsAuthorized()).isEqualTo(3);
        assertThat(copy.writtenDate()).isEqualTo(TODAY);
    }

    @Test
    void approve_pharmacyCanChooseTheRefillsAndExpiry() {
        pending();
        when(prescriptionService.create(any(CreatePrescriptionRequest.class), eq(SAI_KRUPA)))
                .thenReturn(new PrescriptionResponse(NEW_RX_ID, ROHAN, SAI_KRUPA, null, null, "X",
                        null, null, null, null, null, null, null, Prescription.Status.ACTIVE, TODAY, null));

        service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID, new RenewalDecisionRequest(
                Decision.APPROVE, 0L, null, "RX-2026-0100", 1, TODAY.plusDays(90)));

        ArgumentCaptor<CreatePrescriptionRequest> sent = ArgumentCaptor.forClass(CreatePrescriptionRequest.class);
        verify(prescriptionService).create(sent.capture(), eq(SAI_KRUPA));
        assertThat(sent.getValue().refillsAuthorized()).isEqualTo(1);
        assertThat(sent.getValue().expirationDate()).isEqualTo(TODAY.plusDays(90));
    }

    @Test
    void approve_needsTheNewRxNumber() {
        pending();

        assertThatThrownBy(() -> service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.APPROVE, 0L, null, "  ", null, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("newRxNumber");
        verify(prescriptionService, never()).create(any(), any());
    }

    @Test
    void approve_ifTheNewPrescriptionFails_theRequestStaysPending() {
        RenewalRequest r = pending();
        when(prescriptionService.create(any(CreatePrescriptionRequest.class), any(UUID.class)))
                .thenThrow(new PatientServiceUnavailableException("down"));

        assertThatThrownBy(() -> service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.APPROVE, 0L, null, "RX-2026-0101", null, null)))
                .isInstanceOf(PatientServiceUnavailableException.class);
        assertThat(r.getStatus()).isEqualTo(Status.PENDING);
        verify(renewalRepository, never()).saveAndFlush(any());
    }

    @Test
    void decline_needsAReason_andThenDeclines() {
        RenewalRequest r = pending();

        assertThatThrownBy(() -> service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.DECLINE, 0L, " ", null, null, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("reason");

        RenewalResponse response = service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.DECLINE, 0L, "Please see your doctor first", null, null, null));
        assertThat(response.status()).isEqualTo(Status.DECLINED);
        assertThat(r.getDecisionNote()).isEqualTo("Please see your doctor first");
        verify(prescriptionService, never()).create(any(), any());
    }

    @Test
    void decide_staleVersionIsAConflict() {
        pending();

        assertThatThrownBy(() -> service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.DECLINE, 5L, "No", null, null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void decide_onlyThePharmacyThatHoldsTheRequest() {
        pending();

        assertThatThrownBy(() -> service.decide(pharmacy(NAMMA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.DECLINE, 0L, "No", null, null, null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.decide(patient(ROHAN), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.DECLINE, 0L, "No", null, null, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void decide_onlyWhilePending() {
        pending().setStatus(Status.CANCELLED);

        assertThatThrownBy(() -> service.decide(pharmacy(SAI_KRUPA), RENEWAL_ID,
                new RenewalDecisionRequest(Decision.DECLINE, 0L, "No", null, null, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("CANCELLED");
    }

    // ------------------------------------------------------------------ read

    @Test
    void list_patientSeesOwn_pharmacySeesItsQueue_othersRefused() {
        RenewalRequest r = pending();
        when(renewalRepository.findTop100ByPatientIdOrderByRequestedAtDescRenewalIdDesc(ROHAN)).thenReturn(List.of(r));
        when(renewalRepository.findTop100ByPharmacyIdAndStatusOrderByRequestedAtDescRenewalIdDesc(SAI_KRUPA, Status.PENDING))
                .thenReturn(List.of(r));
        when(prescriptionRepository.findAllById(anyList())).thenReturn(List.of(rx));

        assertThat(service.list(patient(ROHAN), null)).hasSize(1);
        assertThat(service.list(patient(ROHAN), Status.APPROVED)).isEmpty();
        assertThat(service.list(pharmacy(SAI_KRUPA), Status.PENDING)).hasSize(1);
        assertThat(service.list(pharmacy(SAI_KRUPA), Status.PENDING).get(0).rxNumber()).isEqualTo("RX-2026-0001");
        assertThatThrownBy(() -> service.list(new CurrentUser(UUID.randomUUID(), Role.ADMIN, null, null), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void get_ownPatientOrHomePharmacyOnly() {
        pending();

        assertThat(service.get(patient(ROHAN), RENEWAL_ID).renewalId()).isEqualTo(RENEWAL_ID);
        assertThat(service.get(pharmacy(SAI_KRUPA), RENEWAL_ID).renewalId()).isEqualTo(RENEWAL_ID);
        assertThatThrownBy(() -> service.get(patient(PRIYA), RENEWAL_ID)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.get(pharmacy(NAMMA), RENEWAL_ID)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void get_unknownIsNotFound() {
        when(renewalRepository.findById(RENEWAL_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(patient(ROHAN), RENEWAL_ID)).isInstanceOf(ResourceNotFoundException.class);
    }
}
