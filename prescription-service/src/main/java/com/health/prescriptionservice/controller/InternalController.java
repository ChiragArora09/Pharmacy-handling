package com.health.prescriptionservice.controller;

import com.health.prescriptionservice.dto.response.MedicationResponse;
import com.health.prescriptionservice.service.MedicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// For other services. A SERVICE login or the ADMIN login is needed.
// Pausing and resuming reminders and recording a pickup no longer have endpoints here: pharmacy-service sends a
// fill.status-changed event and FillEventService does the work.
@Tag(name = "Internal", description = "For other services. A service login or the ADMIN login is needed.")
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class InternalController {

    private final MedicationService medicationService;

    @Operation(summary = "Check a drug key",
            description = "Answers 200 with the medication, or 404 when no medication has this drug key, for example paracetamol:650mg:tablet.")
    @PreAuthorize("hasAnyRole('SERVICE','ADMIN')")
    @GetMapping("/medications/by-drug-key")
    public MedicationResponse byDrugKey(@RequestParam("drugKey") String drugKey) {
        return medicationService.getByDrugKey(drugKey);
    }
}
