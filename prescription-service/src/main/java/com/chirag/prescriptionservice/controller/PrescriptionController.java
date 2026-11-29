package com.chirag.prescriptionservice.controller;

import com.chirag.common.security.CurrentUser;
import com.chirag.prescriptionservice.dto.request.CreatePrescriptionRequest;
import com.chirag.prescriptionservice.dto.request.RecordFillRequest;
import com.chirag.prescriptionservice.dto.response.DuePrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.HousekeepingResult;
import com.chirag.prescriptionservice.dto.response.PageResponse;
import com.chirag.prescriptionservice.dto.response.PrescriptionResponse;
import com.chirag.prescriptionservice.dto.response.RefillEligibilityResponse;
import com.chirag.prescriptionservice.dto.response.UpcomingRefillResponse;
import com.chirag.prescriptionservice.security.PrescriptionAccess;
import com.chirag.prescriptionservice.service.PrescriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// Two checks guard each endpoint:
//   1. @PreAuthorize: which kinds of login may call it (PATIENT, PHARMACY, SERVICE, ADMIN).
//   2. PrescriptionAccess: whether this login may use this prescription (the patient's own, the pharmacy's own).
@Tag(name = "Prescriptions", description = "Prescriptions, fills and refill checks. A patient sees only their own; a pharmacy sees only its own.")
@RestController
@RequestMapping("/api/v1/prescriptions")
@RequiredArgsConstructor
public class PrescriptionController {

    private final PrescriptionService prescriptionService;

    @Operation(summary = "Create a prescription",
            description = "Pharmacy login only. The pharmacy is the one in your token, so the request has no pharmacyId. "
                    + "Get the patientId from GET /api/v1/patients/lookup in patient-service. "
                    + "With 3 refills the prescription allows 4 fills: the first fill and then 3 refills.")
    @PreAuthorize("hasRole('PHARMACY')")
    @PostMapping
    public ResponseEntity<PrescriptionResponse> create(@Valid @RequestBody CreatePrescriptionRequest request) {
        UUID pharmacyId = CurrentUser.current().pharmacyId();
        return ResponseEntity.status(HttpStatus.CREATED).body(prescriptionService.create(request, pharmacyId));
    }

    @Operation(summary = "Get one prescription",
            description = "A patient login sees its own. A pharmacy login sees the ones held at its pharmacy.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY','SERVICE')")
    @GetMapping("/{id}")
    public PrescriptionResponse getById(@PathVariable("id") UUID id) {
        PrescriptionResponse prescription = prescriptionService.getById(id);
        PrescriptionAccess.requireRead(CurrentUser.current(), prescription.patientId(), prescription.pharmacyId());
        return prescription;
    }

    @Operation(summary = "List a patient's prescriptions",
            description = "Newest first. A patient login can ask only for its own patientId. "
                    + "A pharmacy login gets only the prescriptions held at its own pharmacy.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY','SERVICE')")
    @GetMapping(params = "patientId")
    public List<PrescriptionResponse> getByPatient(@RequestParam("patientId") UUID patientId) {
        CurrentUser user = CurrentUser.current();
        if (user.isPharmacy()) {
            return prescriptionService.getByPatientAtPharmacy(patientId, user.pharmacyId());
        }
        if (user.isPatient()) {
            user.requireOwnPatient(patientId);
        }
        return prescriptionService.getByPatient(patientId);
    }

    @Operation(summary = "Prescriptions that are due for a refill",
            description = "Service or admin login only (the reminder service calls this). "
                    + "Active prescriptions whose next refill date is from the 'from' date to the 'to' date, "
                    + "both included, and that have no refill open at the pharmacy. "
                    + "reason is REFILL_DUE (a refill is left) or RENEWAL_NEEDED (none is left).")
    @PreAuthorize("hasAnyRole('SERVICE','ADMIN')")
    @GetMapping("/due")
    public PageResponse<DuePrescriptionResponse> findDue(
            @Parameter(description = "First day, yyyy-MM-dd", example = "2026-11-01")
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, yyyy-MM-dd", example = "2026-12-31")
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Page number, starting at 0")
            @RequestParam(value = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size, 1 to 100")
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return prescriptionService.findDue(from, to, page, size);
    }

    @Operation(summary = "My upcoming refills",
            description = "Patient login only: your own active prescriptions that are overdue, due within the next 'days' days "
                    + "(default 30), or waiting for their first fill. Earliest first. Each card has daysLeft, a state "
                    + "(OVERDUE, DUE_SOON, UPCOMING, AWAITING_FIRST_FILL), whether a refill is open, and whether you can request one now.")
    @PreAuthorize("hasRole('PATIENT')")
    @GetMapping("/upcoming")
    public List<UpcomingRefillResponse> upcoming(
            @Parameter(description = "Look this many days ahead, 1 to 365")
            @RequestParam(value = "days", defaultValue = "30") int days) {
        return prescriptionService.upcomingRefills(CurrentUser.current().patientId(), days);
    }

    @Operation(summary = "Can this prescription be filled now?",
            description = "Always answers 200 for a prescription that exists. eligible is true or false; "
                    + "reason and message say why. pharmacy-service asks this before it opens a fill. "
                    + "A patient or pharmacy login can ask only about its own prescriptions.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY','SERVICE')")
    @GetMapping("/{id}/refill-eligibility")
    public RefillEligibilityResponse checkRefillEligibility(@PathVariable("id") UUID id) {
        PrescriptionResponse prescription = prescriptionService.getById(id);
        PrescriptionAccess.requireRead(CurrentUser.current(), prescription.patientId(), prescription.pharmacyId());
        return prescriptionService.checkRefillEligibility(id);
    }

    @Operation(summary = "Record a fill",
            description = "Pharmacy login (its own prescriptions) or service login. "
                    + "The first fill does not use a refill; each later fill uses one. "
                    + "The body is optional: leave it out, or send {}, for today.")
    @PreAuthorize("hasAnyRole('PHARMACY','SERVICE')")
    @PostMapping("/{id}/fill")
    public PrescriptionResponse recordFill(@PathVariable("id") UUID id,
                                           @RequestBody(required = false) RecordFillRequest request) {
        PrescriptionResponse prescription = prescriptionService.getById(id);
        PrescriptionAccess.requireFill(CurrentUser.current(), prescription.pharmacyId());
        return prescriptionService.recordFill(id, request);
    }

    @Operation(summary = "Cancel a prescription",
            description = "Patient login (its own) or pharmacy login (its own). "
                    + "Only an active prescription can be cancelled. Cancelling twice is fine.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY')")
    @PostMapping("/{id}/cancel")
    public PrescriptionResponse cancel(@PathVariable("id") UUID id) {
        PrescriptionResponse prescription = prescriptionService.getById(id);
        PrescriptionAccess.requireCancel(CurrentUser.current(), prescription.patientId(), prescription.pharmacyId());
        return prescriptionService.cancel(id);
    }

    @Operation(summary = "Run the daily check now",
            description = "Admin login only. Does what the daily job does at 02:30: marks prescriptions EXPIRED "
                    + "(expiration date passed) or COMPLETED (no refill left and the last supply ran out more than 14 days ago).")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/maintenance/close-finished")
    public HousekeepingResult closeFinished() {
        return prescriptionService.closeFinishedPrescriptions();
    }
}
