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
import com.chirag.prescriptionservice.dto.response.RefillEligibilityResponse;
import com.chirag.prescriptionservice.dto.response.UpcomingRefillResponse;
import com.chirag.prescriptionservice.entity.Medication;
import com.chirag.prescriptionservice.entity.Prescriber;
import com.chirag.prescriptionservice.entity.Prescription;
import com.chirag.prescriptionservice.exception.BusinessRuleViolationException;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.mapper.PrescriptionMapper;
import com.chirag.prescriptionservice.repository.PrescriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

// The rules of a prescription's life.
//
//   Fills.   A prescription with 3 refills allows 4 fills: the first (original) fill, then 3 refills.
//            Only a refill uses up a refill. After the last refill the prescription stays ACTIVE with
//            0 refills left, so the patient still gets "you need a new prescription" reminders.
//   Dates.   "Today" comes from an injected Clock (India time), so the tests can fix the date.
//   Ending.  A prescription ends as CANCELLED (by the doctor), EXPIRED (its expiration date passed) or
//            COMPLETED (no refill left and the last supply ran out more than 14 days ago).
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PrescriptionService {

    static final int COMPLETED_AFTER_DAYS = 14;

    private final PrescriptionRepository prescriptionRepository;
    private final MedicationService medicationService;
    private final PrescriberService prescriberService;
    private final Clock clock;
    private final PatientClient patientClient;

    // ------------------------------------------------------------------ create and read

    @Transactional
    // pharmacyId is the pharmacy of the logged-in pharmacy user. It comes from the token, not from the request.
    public PrescriptionResponse create(CreatePrescriptionRequest request, UUID pharmacyId) {
        if (request.writtenDate().isAfter(today())) {
            throw new BusinessRuleViolationException("The written date cannot be in the future");
        }
        if (request.expirationDate() != null && request.expirationDate().isBefore(request.writtenDate())) {
            throw new BusinessRuleViolationException("The expiration date cannot be before the written date");
        }
        String rxNumber = request.rxNumber().trim();
        if (prescriptionRepository.existsByRxNumber(rxNumber)) {
            throw new ConflictException("A prescription with Rx number " + rxNumber + " already exists");
        }
        // The patient must exist in patient-service and have an active account. If patient-service does not
        // answer, nothing is saved and the caller gets a 503.
        PatientClient.PatientStatus patient = patientClient.find(request.patientId())
                .orElseThrow(() -> new BusinessRuleViolationException("No patient found with id " + request.patientId()));
        if (!patient.active()) {
            throw new BusinessRuleViolationException("This patient's account is not active");
        }
        Medication medication = medicationService.findEntityById(request.medicationId());
        Prescriber prescriber = prescriberService.findEntityById(request.prescriberId());

        Prescription prescription = Prescription.builder()
                .patientId(request.patientId())
                .pharmacyId(pharmacyId)
                .medication(medication)
                .prescriber(prescriber)
                .rxNumber(rxNumber)
                .quantityPrescribed(request.quantityPrescribed())
                .daysSupply(request.daysSupply())
                .refillsAuthorized(request.refillsAuthorized())
                .refillsRemaining(request.refillsAuthorized())
                .status(Prescription.Status.ACTIVE)
                .writtenDate(request.writtenDate())
                .expirationDate(request.expirationDate())
                .build();
        return PrescriptionMapper.toResponse(prescriptionRepository.save(prescription));
    }

    public PrescriptionResponse getById(UUID id) {
        return PrescriptionMapper.toResponse(findEntityById(id));
    }

    public List<PrescriptionResponse> getByPatient(UUID patientId) {
        return prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(patientId).stream()
                .map(PrescriptionMapper::toResponse)
                .toList();
    }

    // What one pharmacy may see of a patient: only the prescriptions held at that pharmacy.
    public List<PrescriptionResponse> getByPatientAtPharmacy(UUID patientId, UUID pharmacyId) {
        return prescriptionRepository.findByPatientIdAndPharmacyIdOrderByWrittenDateDesc(patientId, pharmacyId).stream()
                .map(PrescriptionMapper::toResponse)
                .toList();
    }

    // ------------------------------------------------------------------ the due list

    // Prescriptions whose next refill date is between from and to (both included), with no refill open
    // at the pharmacy. Each one says why it is due: REFILL_DUE (a refill is left) or
    // RENEWAL_NEEDED (none is left or it has expired: the patient needs a new prescription).
    public PageResponse<DuePrescriptionResponse> findDue(LocalDate from, LocalDate to, int page, int size) {
        if (from.isAfter(to)) {
            throw new BusinessRuleViolationException("'from' must not be after 'to'");
        }
        Pageable pageable = PageRequest.of(Paging.page(page), Paging.size(size),
                Sort.by("nextRefillDueDate", "rxNumber"));

        Page<Prescription> found = prescriptionRepository
                .findByStatusAndRefillRequestedAtIsNullAndNextRefillDueDateBetween(
                        Prescription.Status.ACTIVE, from, to, pageable);
        return PageResponse.of(found.map(rx -> PrescriptionMapper.toDueResponse(rx, dueReason(rx))));
    }

    // A refill is only possible while the prescription is valid and a refill is left. Otherwise the patient
    // needs a new prescription (this also covers a prescription the daily job has not closed yet).
    private DueReason dueReason(Prescription rx) {
        boolean expired = rx.getExpirationDate() != null && rx.getExpirationDate().isBefore(today());
        return rx.getRefillsRemaining() > 0 && !expired ? DueReason.REFILL_DUE : DueReason.RENEWAL_NEEDED;
    }

    // ------------------------------------------------------------------ the patient's upcoming refills

    static final int DUE_SOON_DAYS = 3;

    // The dashboard list for one patient: active prescriptions that are overdue, due within 'days' days, or
    // waiting for their first fill. Earliest due date first; the ones waiting for a first fill come last.
    public List<UpcomingRefillResponse> upcomingRefills(UUID patientId, int days) {
        if (days < 1 || days > 365) {
            throw new BusinessRuleViolationException("days must be 1 to 365");
        }
        LocalDate today = today();
        LocalDate limit = today.plusDays(days);
        return prescriptionRepository.findByPatientIdOrderByWrittenDateDesc(patientId).stream()
                .filter(rx -> rx.getStatus() == Prescription.Status.ACTIVE)
                .filter(rx -> rx.getNextRefillDueDate() == null || !rx.getNextRefillDueDate().isAfter(limit))
                .map(rx -> toUpcoming(rx, today))
                .sorted(Comparator.comparing(UpcomingRefillResponse::nextRefillDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(UpcomingRefillResponse::rxNumber))
                .toList();
    }

    private UpcomingRefillResponse toUpcoming(Prescription rx, LocalDate today) {
        RefillEligibilityResponse eligibility = evaluateEligibility(rx);
        LocalDate due = rx.getNextRefillDueDate();
        Integer daysLeft = due == null ? null : (int) ChronoUnit.DAYS.between(today, due);
        UpcomingRefillResponse.State state;
        if (due == null) {
            state = UpcomingRefillResponse.State.AWAITING_FIRST_FILL;
        } else if (daysLeft < 0) {
            state = UpcomingRefillResponse.State.OVERDUE;
        } else if (daysLeft <= DUE_SOON_DAYS) {
            state = UpcomingRefillResponse.State.DUE_SOON;
        } else {
            state = UpcomingRefillResponse.State.UPCOMING;
        }
        return new UpcomingRefillResponse(rx.getPrescriptionId(), rx.getRxNumber(), rx.getPharmacyId(),
                PrescriptionMapper.toResponse(rx.getMedication()), due, daysLeft, rx.getRefillsRemaining(), state,
                rx.getRefillRequestedAt() != null, eligibility.eligible(), eligibility.message());
    }

    // ------------------------------------------------------------------ can it be filled now?

    // pharmacy-service asks this before it opens a fill. Always answers (the prescription must exist):
    // eligible true or false, with the reason and a message in plain English.
    public RefillEligibilityResponse checkRefillEligibility(UUID id) {
        return evaluateEligibility(findEntityById(id));
    }

    private RefillEligibilityResponse evaluateEligibility(Prescription rx) {
        if (rx.getStatus() == Prescription.Status.CANCELLED) {
            return refused(rx, EligibilityReason.CANCELLED,
                    "This prescription was cancelled.");
        }
        if (rx.getStatus() == Prescription.Status.COMPLETED) {
            return refused(rx, EligibilityReason.COMPLETED,
                    "All fills of this prescription are done. Please ask your doctor for a new prescription.");
        }
        // The daily job may not have run yet, so the expiration date is checked here as well.
        if (rx.getStatus() == Prescription.Status.EXPIRED
                || (rx.getExpirationDate() != null && rx.getExpirationDate().isBefore(today()))) {
            return refused(rx, EligibilityReason.EXPIRED,
                    "This prescription has expired. Please ask your doctor for a new prescription.");
        }
        if (rx.getLastFilledDate() != null && rx.getRefillsRemaining() <= 0) {
            return refused(rx, EligibilityReason.NO_FILLS_LEFT,
                    "No refills are left on this prescription. Please ask your doctor for a new prescription.");
        }
        if (rx.getRefillRequestedAt() != null) {
            return refused(rx, EligibilityReason.REFILL_ALREADY_REQUESTED,
                    "A refill is already requested for this prescription. Please wait for the pharmacy to finish it.");
        }

        boolean firstFill = rx.getLastFilledDate() == null;
        return new RefillEligibilityResponse(
                rx.getPrescriptionId(), true, EligibilityReason.ELIGIBLE,
                firstFill ? "The first fill of this prescription can be requested." : "A refill can be requested.",
                firstFill ? FillType.ORIGINAL : FillType.REFILL,
                rx.getPatientId(), rx.getPharmacyId(),
                PrescriptionMapper.toResponse(rx.getMedication()), rx.getRefillsRemaining());
    }

    private RefillEligibilityResponse refused(Prescription rx, EligibilityReason reason, String message) {
        return new RefillEligibilityResponse(
                rx.getPrescriptionId(), false, reason, message, null,
                rx.getPatientId(), rx.getPharmacyId(),
                PrescriptionMapper.toResponse(rx.getMedication()), rx.getRefillsRemaining());
    }

    // ------------------------------------------------------------------ fills

    // Records that the pharmacy filled the prescription. The first fill does not use a refill; every
    // later fill uses one. A finished (or cancelled) prescription cannot be filled.
    @Transactional
    public PrescriptionResponse recordFill(UUID id, RecordFillRequest request) {
        Prescription rx = findEntityById(id);

        if (rx.getStatus() != Prescription.Status.ACTIVE) {
            throw new BusinessRuleViolationException(
                    "Cannot fill a prescription with status " + rx.getStatus());
        }

        LocalDate filledDate = (request == null || request.filledDate() == null) ? today() : request.filledDate();
        if (filledDate.isAfter(today())) {
            throw new BusinessRuleViolationException("The filled date cannot be in the future");
        }
        if (filledDate.isBefore(rx.getWrittenDate())) {
            throw new BusinessRuleViolationException("The filled date cannot be before the written date");
        }
        if (rx.getLastFilledDate() != null && filledDate.isBefore(rx.getLastFilledDate())) {
            throw new BusinessRuleViolationException(
                    "The filled date cannot be before the last fill (" + rx.getLastFilledDate() + ")");
        }

        boolean firstFill = rx.getLastFilledDate() == null;
        if (!firstFill) {
            if (rx.getRefillsRemaining() <= 0) {
                throw new BusinessRuleViolationException("No refills remaining on prescription " + id);
            }
            rx.setRefillsRemaining(rx.getRefillsRemaining() - 1);
        }

        rx.setLastFilledDate(filledDate);
        rx.setNextRefillDueDate(filledDate.plusDays(rx.getDaysSupply()));
        // The fill is finished, so reminders for the next refill can start again.
        rx.setRefillRequestedAt(null);
        return PrescriptionMapper.toResponse(prescriptionRepository.save(rx));
    }

    // ------------------------------------------------------------------ reminders and open refills

    // pharmacy-service calls this when a refill is requested. While a refill is open the daily scan skips the
    // prescription, so the patient is not reminded about something already requested. Calling it twice is fine.
    @Transactional
    public PrescriptionResponse pauseReminders(UUID id) {
        Prescription rx = findEntityById(id);
        if (rx.getStatus() != Prescription.Status.ACTIVE) {
            throw new BusinessRuleViolationException(
                    "Cannot pause reminders for a prescription with status " + rx.getStatus());
        }
        if (rx.getRefillRequestedAt() == null) {
            rx.setRefillRequestedAt(today());
            rx = prescriptionRepository.save(rx);
        }
        return PrescriptionMapper.toResponse(rx);
    }

    // pharmacy-service calls this when a refill failed, so reminders start again. Calling it twice is fine.
    @Transactional
    public PrescriptionResponse resumeReminders(UUID id) {
        Prescription rx = findEntityById(id);
        if (rx.getRefillRequestedAt() != null) {
            rx.setRefillRequestedAt(null);
            rx = prescriptionRepository.save(rx);
        }
        return PrescriptionMapper.toResponse(rx);
    }

    // ------------------------------------------------------------------ cancel

    // The doctor cancels an active prescription. Cancelling twice is fine. An expired or completed
    // prescription cannot be cancelled: it has already ended.
    @Transactional
    public PrescriptionResponse cancel(UUID id) {
        Prescription rx = findEntityById(id);

        if (rx.getStatus() == Prescription.Status.CANCELLED) {
            return PrescriptionMapper.toResponse(rx);
        }
        if (rx.getStatus() != Prescription.Status.ACTIVE) {
            throw new BusinessRuleViolationException(
                    "Cannot cancel a prescription with status " + rx.getStatus());
        }
        rx.setStatus(Prescription.Status.CANCELLED);
        rx.setNextRefillDueDate(null);
        rx.setRefillRequestedAt(null);
        return PrescriptionMapper.toResponse(prescriptionRepository.save(rx));
    }

    // ------------------------------------------------------------------ the daily job

    // Closes prescriptions that have ended on their own:
    //   EXPIRED    the expiration date has passed (a prescription with a refill still open at the pharmacy
    //              waits until that fill is finished),
    //   COMPLETED  no refill is left and the last supply ran out more than 14 days ago.
    // An expired prescription is never counted twice: part 1 runs first.
    @Transactional
    public HousekeepingResult closeFinishedPrescriptions() {
        LocalDate today = today();
        int expired = prescriptionRepository.markExpired(
                Prescription.Status.ACTIVE, Prescription.Status.EXPIRED, today);
        int completed = prescriptionRepository.markCompleted(
                Prescription.Status.ACTIVE, Prescription.Status.COMPLETED, today.minusDays(COMPLETED_AFTER_DAYS));
        return new HousekeepingResult(expired, completed);
    }

    // ------------------------------------------------------------------ helpers

    private Prescription findEntityById(UUID id) {
        return prescriptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prescription not found: " + id));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
