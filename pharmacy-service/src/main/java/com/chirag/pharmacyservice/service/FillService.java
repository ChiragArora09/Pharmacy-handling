package com.chirag.pharmacyservice.service;

import com.chirag.common.events.EventTypes;
import com.chirag.common.events.FillStatusChangedEvent;
import com.chirag.common.events.Topics;
import com.chirag.common.security.CurrentUser;
import com.chirag.pharmacyservice.client.Eligibility;
import com.chirag.pharmacyservice.client.PrescriptionClient;
import com.chirag.pharmacyservice.dto.request.StatusChangeRequest;
import com.chirag.pharmacyservice.dto.response.FillHistoryResponse;
import com.chirag.pharmacyservice.dto.response.FillResponse;
import com.chirag.pharmacyservice.dto.response.FillStatsResponse;
import com.chirag.pharmacyservice.dto.response.FillSummaryResponse;
import com.chirag.pharmacyservice.entity.FillRecord;
import com.chirag.pharmacyservice.entity.FillRecord.FillStatus;
import com.chirag.pharmacyservice.entity.FillStatusHistory;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.exception.ConflictException;
import com.chirag.pharmacyservice.exception.ResourceNotFoundException;
import com.chirag.pharmacyservice.mapper.FillMapper;
import com.chirag.pharmacyservice.outbox.OutboxWriter;
import com.chirag.pharmacyservice.repository.FillRecordRepository;
import com.chirag.pharmacyservice.repository.FillStatusHistoryRepository;
import com.chirag.pharmacyservice.repository.PharmacyRepository;
import com.chirag.pharmacyservice.security.FillAccess;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

// The life of a fill: request, status moves, history.
//
//   Request.    A refill goes to the prescription's home pharmacy. prescription-service is asked first
//               whether the prescription can be filled; if it does not answer nothing is saved.
//   Repeat.     The same patient sending the same Idempotency-Key gets the first fill back, not a second one.
//   One open.   The database allows one open fill per prescription (unique index), as a safety net.
//   Moves.      Only the moves in FillStatusRules. Every move needs the version the caller saw (stale = 409)
//               and writes one history row.
//   Events.     Every new fill and every move writes a fill.status-changed event to the outbox table in the same
//               transaction, so the change and its event are saved together or not at all. The relay publishes it to
//               Kafka. prescription-service and notification-service react to the event: PENDING pauses reminders,
//               PICKED_UP records the fill, FAILED or CANCELLED lets reminders resume, READY_FOR_PICKUP sends an email.
@Service
@Transactional(readOnly = true)
public class FillService {

    static final String SYSTEM = "system";

    private final FillRecordRepository fillRepository;
    private final FillStatusHistoryRepository historyRepository;
    private final PharmacyRepository pharmacyRepository;
    private final PrescriptionClient prescriptionClient;
    private final OutboxWriter outbox;
    private final Clock clock;
    private final int staleAfterDays;

    public FillService(FillRecordRepository fillRepository,
                       FillStatusHistoryRepository historyRepository,
                       PharmacyRepository pharmacyRepository,
                       PrescriptionClient prescriptionClient,
                       OutboxWriter outbox,
                       Clock clock,
                       @Value("${app.fills.stale-after-days:14}") int staleAfterDays) {
        this.fillRepository = fillRepository;
        this.historyRepository = historyRepository;
        this.pharmacyRepository = pharmacyRepository;
        this.prescriptionClient = prescriptionClient;
        this.outbox = outbox;
        this.clock = clock;
        this.staleAfterDays = staleAfterDays;
    }

    // created is false when the answer is the fill from an earlier request with the same key.
    public record RefillResult(FillResponse fill, boolean created) {
    }

    // ------------------------------------------------------------------ requests

    // A patient asks for a refill (or for the first fill) of one of their own prescriptions.
    @Transactional
    public RefillResult requestRefill(CurrentUser patient, UUID prescriptionId, String idempotencyKey) {
        if (!patient.isPatient()) {
            throw new AccessDeniedException("Only a patient can request a refill.");
        }
        String key = idempotencyKey == null ? "" : idempotencyKey.trim();
        if (key.isEmpty() || key.length() > 64) {
            throw new BusinessRuleViolationException("The Idempotency-Key header must be 1 to 64 characters");
        }

        // A repeat: same patient, same key.
        var earlier = fillRepository.findByPatientIdAndIdempotencyKey(patient.patientId(), key);
        if (earlier.isPresent()) {
            FillRecord fill = earlier.get();
            if (!fill.getPrescriptionId().equals(prescriptionId)) {
                throw new ConflictException("This Idempotency-Key was already used for a different prescription. Use a new key.");
            }
            return new RefillResult(FillMapper.toResponse(fill), false);
        }

        Eligibility eligibility = prescriptionClient.checkEligibility(prescriptionId);
        // Another patient's prescription looks like one that does not exist.
        if (!patient.patientId().equals(eligibility.patientId())) {
            throw new ResourceNotFoundException("Prescription not found: " + prescriptionId);
        }
        if (!eligibility.eligible()) {
            throw new ConflictException(eligibility.message());
        }

        FillRecord fill = openFill(eligibility, key, patient, "Refill requested");
        return new RefillResult(FillMapper.toResponse(fill), true);
    }

    // A pharmacy starts the first (original) fill of a prescription it wrote.
    @Transactional
    public FillResponse startOriginal(CurrentUser pharmacy, UUID prescriptionId) {
        if (!pharmacy.isPharmacy()) {
            throw new AccessDeniedException("Only a pharmacy can start an original fill.");
        }
        Eligibility eligibility = prescriptionClient.checkEligibility(prescriptionId);
        FillAccess.requireOwnPharmacy(pharmacy, eligibility.pharmacyId());
        if (!eligibility.eligible()) {
            throw new ConflictException(eligibility.message());
        }
        if (!"ORIGINAL".equals(eligibility.fillType())) {
            throw new ConflictException("The first fill of this prescription is already done. The patient can request a refill from the app.");
        }

        // A pharmacy has no key from an app, so it gets a new one each time. A double click is stopped
        // by the eligibility check (a fill is already open).
        String key = "ORIG-" + UUID.randomUUID();
        FillRecord fill = openFill(eligibility, key, pharmacy, "Original fill started by the pharmacy");
        return FillMapper.toResponse(fill);
    }

    // Saves a PENDING fill at the prescription's home pharmacy, with its first history row.
    private FillRecord openFill(Eligibility eligibility, String key, CurrentUser by, String note) {
        Pharmacy pharmacy = pharmacyRepository.findById(eligibility.pharmacyId())
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy not found: " + eligibility.pharmacyId()));
        String medicationName = eligibility.medication() == null || eligibility.medication().name() == null
                ? "Medicine" : eligibility.medication().name();

        FillRecord fill = fillRepository.saveAndFlush(FillRecord.builder()
                .prescriptionId(eligibility.prescriptionId())
                .patientId(eligibility.patientId())
                .medicationName(medicationName)
                .pharmacy(pharmacy)
                .idempotencyKey(key)
                .fillStatus(FillStatus.PENDING)
                .requestedAt(LocalDateTime.now(clock))
                .build());
        addHistory(fill, null, FillStatus.PENDING, changedBy(by), note);
        publish(fill, null, FillStatus.PENDING, null);
        return fill;
    }

    // ------------------------------------------------------------------ reading

    public List<FillResponse> list(CurrentUser user, FillStatus status) {
        return list(user, status, null);
    }

    // prescriptionId is optional: only the fills of that prescription (still only the ones the caller may see).
    public List<FillResponse> list(CurrentUser user, FillStatus status, UUID prescriptionId) {
        if (prescriptionId != null) {
            return listForPrescription(user, status, prescriptionId);
        }
        List<FillRecord> fills;
        if (user.isPatient()) {
            fills = fillRepository.findTop100ByPatientIdOrderByRequestedAtDescFillRecordIdDesc(user.patientId());
            if (status != null) {
                fills = fills.stream().filter(f -> f.getFillStatus() == status).toList();
            }
        } else if (user.isPharmacy()) {
            fills = status == null
                    ? fillRepository.findTop100ByPharmacy_PharmacyIdOrderByRequestedAtDescFillRecordIdDesc(user.pharmacyId())
                    : fillRepository.findTop100ByPharmacy_PharmacyIdAndFillStatusOrderByRequestedAtDescFillRecordIdDesc(user.pharmacyId(), status);
        } else {
            throw new AccessDeniedException("Only a patient or a pharmacy can list fills.");
        }
        return fills.stream().map(FillMapper::toResponse).toList();
    }

    private List<FillResponse> listForPrescription(CurrentUser user, FillStatus status, UUID prescriptionId) {
        if (!user.isPatient() && !user.isPharmacy()) {
            throw new AccessDeniedException("Only a patient or a pharmacy can list fills.");
        }
        return fillRepository.findTop100ByPrescriptionIdOrderByRequestedAtDescFillRecordIdDesc(prescriptionId).stream()
                .filter(f -> user.isPatient() ? user.ownsPatient(f.getPatientId())
                        : user.ownsPharmacy(f.getPharmacy().getPharmacyId()))
                .filter(f -> status == null || f.getFillStatus() == status)
                .map(FillMapper::toResponse)
                .toList();
    }

    public FillResponse get(CurrentUser user, UUID fillId) {
        return FillMapper.toResponse(findReadable(user, fillId));
    }

    public List<FillHistoryResponse> history(CurrentUser user, UUID fillId) {
        FillRecord fill = findReadable(user, fillId);
        return historyRepository.findByFillRecord_FillRecordIdOrderByHistoryIdAsc(fill.getFillRecordId())
                .stream().map(FillMapper::toResponse).toList();
    }

    private FillRecord findReadable(CurrentUser user, UUID fillId) {
        FillRecord fill = findFill(fillId);
        FillAccess.requireRead(user, fill.getPatientId(), fill.getPharmacy().getPharmacyId());
        return fill;
    }

    // ------------------------------------------------------------------ status moves

    @Transactional
    public FillResponse changeStatus(CurrentUser pharmacy, UUID fillId, StatusChangeRequest request) {
        FillRecord fill = findFill(fillId);
        FillAccess.requireOwnPharmacy(pharmacy, fill.getPharmacy().getPharmacyId());

        // First: is the caller looking at the current fill?
        if (!fill.getVersion().equals(request.expectedVersion())) {
            throw new ConflictException("This fill was changed by someone else. Reload it and try again. "
                    + "Its version is now " + fill.getVersion() + ".");
        }
        FillStatus from = fill.getFillStatus();
        FillStatus to = request.toStatus();
        FillStatusRules.requireAllowed(from, to);

        LocalDateTime now = LocalDateTime.now(clock);
        fill.setFillStatus(to);
        if (to == FillStatus.READY_FOR_PICKUP) {
            fill.setFilledAt(now);
        }
        if (to == FillStatus.PICKED_UP) {
            fill.setPickedUpAt(now);
        }
        String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
        if (note != null) {
            fill.setNotes(note);
        }
        // Saved first, so the database checks the version before anything is announced.
        fillRepository.saveAndFlush(fill);
        addHistory(fill, from, to, changedBy(pharmacy), note);
        publish(fill, from, to, note);
        return FillMapper.toResponse(fill);
    }

    // A patient takes back a refill request. Only while the pharmacy has not started (PENDING) or is waiting
    // for stock (OUT_OF_STOCK). Reminders resume, so the patient is reminded again when it is due.
    @Transactional
    public FillResponse cancel(CurrentUser patient, UUID fillId) {
        if (!patient.isPatient()) {
            throw new AccessDeniedException("Only a patient can cancel their own refill request.");
        }
        FillRecord fill = findFill(fillId);
        if (!patient.patientId().equals(fill.getPatientId())) {
            throw new AccessDeniedException("You are not allowed to do this.");
        }
        FillStatus from = fill.getFillStatus();
        FillStatusRules.requireAllowed(from, FillStatus.CANCELLED);

        String note = "Cancelled by the patient";
        fill.setFillStatus(FillStatus.CANCELLED);
        fill.setNotes(note);
        fillRepository.saveAndFlush(fill);
        addHistory(fill, from, FillStatus.CANCELLED, changedBy(patient), note);
        publish(fill, from, FillStatus.CANCELLED, note);
        return FillMapper.toResponse(fill);
    }

    // The pharmacy's queue in numbers.
    public FillSummaryResponse summary(CurrentUser pharmacy) {
        if (!pharmacy.isPharmacy()) {
            throw new AccessDeniedException("Only a pharmacy can see its queue summary.");
        }
        UUID id = pharmacy.pharmacyId();
        long pending = count(id, FillStatus.PENDING);
        long inProgress = count(id, FillStatus.IN_PROGRESS);
        long ready = count(id, FillStatus.READY_FOR_PICKUP);
        long outOfStock = count(id, FillStatus.OUT_OF_STOCK);
        return new FillSummaryResponse(pending, inProgress, ready, outOfStock,
                count(id, FillStatus.PICKED_UP), count(id, FillStatus.FAILED), count(id, FillStatus.CANCELLED),
                pending + inProgress + ready + outOfStock);
    }

    static final int MAX_STATS_DAYS = 31;
    static final int DEFAULT_STATS_DAYS = 7;

    // Numbers per day for the pharmacy's own fills. Without dates: the last 7 days, today included.
    // At most 31 days. Counted in Java from the fills of the range, which is small for one pharmacy.
    public FillStatsResponse stats(CurrentUser pharmacy, LocalDate from, LocalDate to) {
        if (!pharmacy.isPharmacy()) {
            throw new AccessDeniedException("Only a pharmacy can see its daily numbers.");
        }
        LocalDate end = to != null ? to : LocalDate.now(clock);
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_STATS_DAYS - 1L);
        if (start.isAfter(end)) {
            throw new BusinessRuleViolationException("'from' must not be after 'to'");
        }
        if (Duration.between(start.atStartOfDay(), end.plusDays(1).atStartOfDay()).toDays() > MAX_STATS_DAYS) {
            throw new BusinessRuleViolationException("Ask for at most " + MAX_STATS_DAYS + " days at a time");
        }
        List<FillRecord> fills = fillRepository.findByPharmacy_PharmacyIdAndRequestedAtGreaterThanEqualAndRequestedAtLessThan(
                pharmacy.pharmacyId(), start.atStartOfDay(), end.plusDays(1).atStartOfDay());

        Map<LocalDate, long[]> perDay = new TreeMap<>();   // requested, pickedUp, failed, cancelled
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            perDay.put(d, new long[4]);
        }
        List<Double> toReady = new ArrayList<>();
        List<Double> toPickup = new ArrayList<>();
        for (FillRecord f : fills) {
            long[] row = perDay.get(f.getRequestedAt().toLocalDate());
            row[0]++;
            if (f.getFillStatus() == FillStatus.PICKED_UP) row[1]++;
            if (f.getFillStatus() == FillStatus.FAILED) row[2]++;
            if (f.getFillStatus() == FillStatus.CANCELLED) row[3]++;
            if (f.getFilledAt() != null) toReady.add(hours(f.getRequestedAt(), f.getFilledAt()));
            if (f.getPickedUpAt() != null) toPickup.add(hours(f.getRequestedAt(), f.getPickedUpAt()));
        }
        List<FillStatsResponse.Day> days = new ArrayList<>();
        long requested = 0, pickedUp = 0, failed = 0, cancelled = 0;
        for (Map.Entry<LocalDate, long[]> e : perDay.entrySet()) {
            long[] r = e.getValue();
            days.add(new FillStatsResponse.Day(e.getKey(), r[0], r[1], r[2], r[3]));
            requested += r[0];
            pickedUp += r[1];
            failed += r[2];
            cancelled += r[3];
        }
        return new FillStatsResponse(start, end, requested, pickedUp, failed, cancelled,
                average(toReady), average(toPickup), days);
    }

    private static double hours(LocalDateTime from, LocalDateTime to) {
        return Duration.between(from, to).toMinutes() / 60.0;
    }

    // One decimal; null when there is nothing to average.
    private static Double average(List<Double> values) {
        if (values.isEmpty()) {
            return null;
        }
        double avg = values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        return Math.round(avg * 10) / 10.0;
    }

    private long count(UUID pharmacyId, FillStatus status) {
        return fillRepository.countByPharmacy_PharmacyIdAndFillStatus(pharmacyId, status);
    }

    // ------------------------------------------------------------------ the stale-fill job

    // The ids of open fills that have not moved for staleAfterDays. Read first, then each one is
    // closed in its own transaction (failStaleFill), so one problem does not stop the rest.
    public List<UUID> findStaleFillIds() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(staleAfterDays);
        return fillRepository.findByFillStatusInAndUpdatedAtBefore(FillStatusRules.OPEN, cutoff)
                .stream().map(FillRecord::getFillRecordId).toList();
    }

    // Moves one stale fill to FAILED and lets reminders resume. Returns false when there was nothing to do
    // (the fill moved in the meantime).
    @Transactional
    public boolean failStaleFill(UUID fillId) {
        FillRecord fill = fillRepository.findById(fillId).orElse(null);
        if (fill == null || !FillStatusRules.isOpen(fill.getFillStatus())) {
            return false;
        }
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(staleAfterDays);
        if (fill.getUpdatedAt() != null && !fill.getUpdatedAt().isBefore(cutoff)) {
            return false;
        }
        FillStatus from = fill.getFillStatus();
        String note = (from == FillStatus.READY_FOR_PICKUP ? "Not collected" : "Not processed")
                + " within " + staleAfterDays + " days";
        fill.setFillStatus(FillStatus.FAILED);
        fill.setNotes(note);
        fillRepository.saveAndFlush(fill);
        addHistory(fill, from, FillStatus.FAILED, SYSTEM, note);
        publish(fill, from, FillStatus.FAILED, note);
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private FillRecord findFill(UUID fillId) {
        return fillRepository.findById(fillId)
                .orElseThrow(() -> new ResourceNotFoundException("Fill not found: " + fillId));
    }

    // Writes the fill.status-changed event to the outbox, in the transaction of the change.
    private void publish(FillRecord fill, FillStatus from, FillStatus to, String note) {
        Pharmacy pharmacy = fill.getPharmacy();
        FillStatusChangedEvent event = new FillStatusChangedEvent(
                fill.getFillRecordId(), fill.getPrescriptionId(), fill.getPatientId(),
                pharmacy.getPharmacyId(), pharmacy.getName(), pharmacy.getPhone(),
                fill.getMedicationName(),
                from == null ? null : from.name(), to.name(), note,
                Instant.now(clock).toString());
        long version = fill.getVersion() == null ? 0L : fill.getVersion();
        // Key: the prescription id, so all events of one prescription stay in order.
        outbox.add(Topics.FILL_STATUS_CHANGED, EventTypes.FILL_STATUS_CHANGED, fill.getPrescriptionId().toString(), version, event);
    }

    private void addHistory(FillRecord fill, FillStatus from, FillStatus to, String by, String note) {
        historyRepository.save(FillStatusHistory.builder()
                .fillRecord(fill).fromStatus(from).toStatus(to).changedBy(by).note(note).build());
    }

    private static String changedBy(CurrentUser user) {
        return "user " + user.userId();
    }
}
