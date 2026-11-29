package com.chirag.prescriptionservice.service;

import com.chirag.common.security.CurrentUser;
import com.chirag.prescriptionservice.dto.request.CreatePrescriptionRequest;
import com.chirag.prescriptionservice.dto.request.CreateRenewalRequest;
import com.chirag.prescriptionservice.dto.request.RenewalDecisionRequest;
import com.chirag.prescriptionservice.dto.response.EligibilityReason;
import com.chirag.prescriptionservice.dto.response.PrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.RefillEligibilityResponse;
import com.chirag.prescriptionservice.dto.response.RenewalResponse;
import com.chirag.prescriptionservice.entity.Prescription;
import com.chirag.prescriptionservice.entity.RenewalRequest;
import com.chirag.prescriptionservice.entity.RenewalRequest.Status;
import com.chirag.prescriptionservice.exception.BusinessRuleViolationException;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.repository.PrescriptionRepository;
import com.chirag.prescriptionservice.repository.RenewalRepository;
import com.chirag.prescriptionservice.security.RenewalAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

// Asking for a new prescription when the old one has no refills left or has expired.
//
//   Patient   asks (only when a refill is not possible any more), may cancel while it is PENDING.
//   Pharmacy  that holds the prescription approves (a new prescription is written, copied from the old one)
//             or declines (with a reason).
//   Rules     one PENDING request per prescription (also enforced by a database index); a decision needs the
//             version the pharmacy saw; PENDING is the only status that can change.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RenewalService {

    // Reasons for which a renewal makes sense: no refill can be requested any more.
    private static final Set<EligibilityReason> RENEWABLE = Set.of(
            EligibilityReason.NO_FILLS_LEFT, EligibilityReason.EXPIRED, EligibilityReason.COMPLETED);

    private final RenewalRepository renewalRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionService prescriptionService;
    private final Clock clock;

    // ------------------------------------------------------------------ patient: ask

    @Transactional
    public RenewalResponse request(CurrentUser patient, CreateRenewalRequest request) {
        if (!patient.isPatient()) {
            throw new AccessDeniedException("Only a patient can ask for a renewal.");
        }
        Prescription rx = prescriptionRepository.findById(request.prescriptionId())
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + request.prescriptionId()));
        // Someone else's prescription looks the same as one that does not exist.
        if (!patient.ownsPatient(rx.getPatientId())) {
            throw new ResourceNotFoundException("Prescription not found: " + request.prescriptionId());
        }
        RefillEligibilityResponse eligibility = prescriptionService.checkRefillEligibility(rx.getPrescriptionId());
        if (eligibility.eligible()) {
            throw new BusinessRuleViolationException(
                    "This prescription can still be filled. Request a refill instead of a renewal.");
        }
        if (!RENEWABLE.contains(eligibility.reason())) {
            throw new BusinessRuleViolationException(eligibility.message());
        }
        if (renewalRepository.existsByPrescriptionIdAndStatus(rx.getPrescriptionId(), Status.PENDING)) {
            throw new ConflictException("A renewal is already requested for this prescription");
        }
        RenewalRequest renewal = RenewalRequest.builder()
                .prescriptionId(rx.getPrescriptionId())
                .patientId(rx.getPatientId())
                .pharmacyId(rx.getPharmacyId())
                .status(Status.PENDING)
                .patientNote(blankToNull(request.note()))
                .requestedAt(now())
                .build();
        // saveAndFlush: if two requests race, the unique index stops the second one here, as a 409.
        return toResponse(renewalRepository.saveAndFlush(renewal), rx);
    }

    // ------------------------------------------------------------------ patient: cancel

    @Transactional
    public RenewalResponse cancel(CurrentUser patient, UUID renewalId) {
        if (!patient.isPatient()) {
            throw new AccessDeniedException("Only a patient can cancel their own renewal request.");
        }
        RenewalRequest renewal = findRenewal(renewalId);
        if (!patient.ownsPatient(renewal.getPatientId())) {
            throw new AccessDeniedException("You are not allowed to do this.");
        }
        requirePending(renewal);
        renewal.setStatus(Status.CANCELLED);
        renewal.setDecidedAt(now());
        renewal.setDecidedBy(who(patient));
        return toResponse(renewalRepository.saveAndFlush(renewal), prescriptionOf(renewal));
    }

    // ------------------------------------------------------------------ pharmacy: decide

    @Transactional
    public RenewalResponse decide(CurrentUser pharmacy, UUID renewalId, RenewalDecisionRequest request) {
        if (!pharmacy.isPharmacy()) {
            throw new AccessDeniedException("Only a pharmacy can decide a renewal request.");
        }
        RenewalRequest renewal = findRenewal(renewalId);
        if (!pharmacy.ownsPharmacy(renewal.getPharmacyId())) {
            throw new AccessDeniedException("You are not allowed to do this.");
        }
        requirePending(renewal);
        if (!renewal.getVersion().equals(request.expectedVersion())) {
            throw new ConflictException("This request was changed by someone else. It is now at version "
                    + renewal.getVersion() + ", you sent " + request.expectedVersion() + ". Read it again.");
        }
        Prescription old = prescriptionOf(renewal);

        if (request.decision() == RenewalDecisionRequest.Decision.DECLINE) {
            if (isBlank(request.decisionNote())) {
                throw new BusinessRuleViolationException("Please give a reason when declining (decisionNote)");
            }
            renewal.setStatus(Status.DECLINED);
        } else {
            if (isBlank(request.newRxNumber())) {
                throw new BusinessRuleViolationException("Please give the number of the new prescription (newRxNumber)");
            }
            // The new prescription is a copy of the old one with a new number and today's date. It goes through the
            // normal create(), so every rule applies (new Rx number, the patient must be active, ...).
            // If anything fails here, nothing in this method is saved.
            PrescriptionResponse created = prescriptionService.create(new CreatePrescriptionRequest(
                    old.getPatientId(), old.getMedication().getMedicationId(), old.getPrescriber().getPrescriberId(),
                    request.newRxNumber().trim(), old.getQuantityPrescribed(), old.getDaysSupply(),
                    request.refillsAuthorized() != null ? request.refillsAuthorized() : old.getRefillsAuthorized(),
                    now().toLocalDate(), request.expirationDate()), pharmacy.pharmacyId());
            renewal.setStatus(Status.APPROVED);
            renewal.setNewPrescriptionId(created.prescriptionId());
        }
        renewal.setDecisionNote(blankToNull(request.decisionNote()));
        renewal.setDecidedAt(now());
        renewal.setDecidedBy(who(pharmacy));
        return toResponse(renewalRepository.saveAndFlush(renewal), old);
    }

    // ------------------------------------------------------------------ read

    // A patient sees their own requests. A pharmacy sees the requests for prescriptions it holds, and can filter by status.
    public List<RenewalResponse> list(CurrentUser user, Status status) {
        List<RenewalRequest> found;
        if (user.isPatient()) {
            found = renewalRepository.findTop100ByPatientIdOrderByRequestedAtDescRenewalIdDesc(user.patientId());
            if (status != null) {
                found = found.stream().filter(r -> r.getStatus() == status).toList();
            }
        } else if (user.isPharmacy()) {
            found = status == null
                    ? renewalRepository.findTop100ByPharmacyIdOrderByRequestedAtDescRenewalIdDesc(user.pharmacyId())
                    : renewalRepository.findTop100ByPharmacyIdAndStatusOrderByRequestedAtDescRenewalIdDesc(user.pharmacyId(), status);
        } else {
            throw new AccessDeniedException("Only a patient or a pharmacy can list renewal requests.");
        }
        Map<UUID, Prescription> prescriptions = prescriptionRepository
                .findAllById(found.stream().map(RenewalRequest::getPrescriptionId).distinct().toList()).stream()
                .collect(Collectors.toMap(Prescription::getPrescriptionId, Function.identity()));
        return found.stream().map(r -> toResponse(r, prescriptions.get(r.getPrescriptionId()))).toList();
    }

    public RenewalResponse get(CurrentUser user, UUID renewalId) {
        RenewalRequest renewal = findRenewal(renewalId);
        RenewalAccess.requireRead(user, renewal.getPatientId(), renewal.getPharmacyId());
        return toResponse(renewal, prescriptionOf(renewal));
    }

    // ------------------------------------------------------------------ helpers

    private RenewalRequest findRenewal(UUID id) {
        return renewalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Renewal request not found: " + id));
    }

    private Prescription prescriptionOf(RenewalRequest renewal) {
        return prescriptionRepository.findById(renewal.getPrescriptionId())
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + renewal.getPrescriptionId()));
    }

    private static void requirePending(RenewalRequest renewal) {
        if (renewal.getStatus() != Status.PENDING) {
            throw new BusinessRuleViolationException("This renewal request is already " + renewal.getStatus()
                    + ". Only a PENDING request can change.");
        }
    }

    private RenewalResponse toResponse(RenewalRequest r, Prescription rx) {
        return new RenewalResponse(r.getRenewalId(), r.getPrescriptionId(),
                rx == null ? null : rx.getRxNumber(),
                rx == null ? null : rx.getMedication().getName(),
                r.getPatientId(), r.getPharmacyId(), r.getStatus(), r.getPatientNote(), r.getDecisionNote(),
                r.getNewPrescriptionId(), r.getRequestedAt(), r.getDecidedAt(), r.getVersion());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String who(CurrentUser user) {
        return "user " + user.userId();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String blankToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }
}
