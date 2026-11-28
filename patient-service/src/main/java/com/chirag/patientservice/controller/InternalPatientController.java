package com.chirag.patientservice.controller;

import com.chirag.patientservice.dto.response.ContactResponse;
import com.chirag.patientservice.service.PatientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

// For other services, not for people. The paths start with /internal, and the gateway (Step 7) will
// never route them to the outside.
@Tag(name = "Internal", description = "For other services. A service login or the ADMIN login is needed.")
@RestController
@RequestMapping("/internal/patients")
@RequiredArgsConstructor
public class InternalPatientController {

    private final PatientService patientService;

    @Operation(summary = "Contact details of a patient",
            description = "notification-service asks this before it sends a reminder. Service or ADMIN login only.")
    @PreAuthorize("hasAnyRole('SERVICE','ADMIN')")
    @GetMapping("/{patientId}/contact")
    public ContactResponse contact(@PathVariable("patientId") UUID patientId) {
        return patientService.contactFor(patientId);
    }
}
