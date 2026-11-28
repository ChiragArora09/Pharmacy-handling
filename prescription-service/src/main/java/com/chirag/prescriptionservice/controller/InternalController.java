package com.chirag.prescriptionservice.controller;

import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.dto.response.PrescriptionResponse;
import com.chirag.prescriptionservice.service.MedicationService;
import com.chirag.prescriptionservice.service.PrescriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

// For other services (pharmacy-service in Step 3C). A SERVICE login or the ADMIN login is needed.
// In Step 5 the two reminder calls are replaced by events.
@Tag(name = "Internal", description = "For other services. A service login or the ADMIN login is needed.")
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class InternalController {

    private final PrescriptionService prescriptionService;
    private final MedicationService medicationService;

    @Operation(summary = "Pause reminders for a prescription",
            description = "Called when a refill is requested. The daily scan then skips this prescription. Calling it twice is fine.")
    @PreAuthorize("hasAnyRole('SERVICE','ADMIN')")
    @PostMapping("/prescriptions/{id}/pause-reminders")
    public PrescriptionResponse pauseReminders(@PathVariable("id") UUID id) {
        return prescriptionService.pauseReminders(id);
    }

    @Operation(summary = "Resume reminders for a prescription",
            description = "Called when a refill failed. Calling it twice is fine.")
    @PreAuthorize("hasAnyRole('SERVICE','ADMIN')")
    @PostMapping("/prescriptions/{id}/resume-reminders")
    public PrescriptionResponse resumeReminders(@PathVariable("id") UUID id) {
        return prescriptionService.resumeReminders(id);
    }

    @Operation(summary = "Check a drug key",
            description = "Answers 200 with the medication, or 404 when no medication has this drug key, for example paracetamol:650mg:tablet.")
    @PreAuthorize("hasAnyRole('SERVICE','ADMIN')")
    @GetMapping("/medications/by-drug-key")
    public MedicationResponse byDrugKey(@RequestParam("drugKey") String drugKey) {
        return medicationService.getByDrugKey(drugKey);
    }
}
