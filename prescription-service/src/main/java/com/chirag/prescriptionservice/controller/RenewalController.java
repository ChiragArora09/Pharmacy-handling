package com.chirag.prescriptionservice.controller;

import com.chirag.common.security.CurrentUser;
import com.chirag.prescriptionservice.dto.request.CreateRenewalRequest;
import com.chirag.prescriptionservice.dto.request.RenewalDecisionRequest;
import com.chirag.prescriptionservice.dto.response.RenewalResponse;
import com.chirag.prescriptionservice.entity.RenewalRequest;
import com.chirag.prescriptionservice.service.RenewalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

import java.util.List;
import java.util.UUID;

@Tag(name = "Renewals", description = "Asking the pharmacy for a new prescription when there are no refills left or it has expired.")
@RestController
@RequestMapping("/api/v1/renewals")
@RequiredArgsConstructor
public class RenewalController {

    private final RenewalService renewalService;

    @Operation(summary = "Ask for a renewal",
            description = "Patient login only, for your own prescription. Allowed when no refill can be requested any more "
                    + "(no refills left, expired, or completed). 400 when a refill is still possible, 409 when a request is already pending.")
    @PreAuthorize("hasRole('PATIENT')")
    @PostMapping
    public ResponseEntity<RenewalResponse> request(@Valid @RequestBody CreateRenewalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(renewalService.request(CurrentUser.current(), request));
    }

    @Operation(summary = "List renewal requests",
            description = "A patient sees their own. A pharmacy sees those for prescriptions it holds (newest first, at most 100), "
                    + "and can filter with status, for example PENDING.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY')")
    @GetMapping
    public List<RenewalResponse> list(
            @Parameter(description = "PENDING, APPROVED, DECLINED or CANCELLED")
            @RequestParam(value = "status", required = false) RenewalRequest.Status status) {
        return renewalService.list(CurrentUser.current(), status);
    }

    @Operation(summary = "Get one renewal request", description = "Your own as a patient, or one held at your pharmacy.")
    @PreAuthorize("hasAnyRole('PATIENT','PHARMACY')")
    @GetMapping("/{id}")
    public RenewalResponse getById(@PathVariable("id") UUID id) {
        return renewalService.get(CurrentUser.current(), id);
    }

    @Operation(summary = "Cancel my renewal request",
            description = "Patient login only, for your own request, while it is PENDING.")
    @PreAuthorize("hasRole('PATIENT')")
    @PostMapping("/{id}/cancel")
    public RenewalResponse cancel(@PathVariable("id") UUID id) {
        return renewalService.cancel(CurrentUser.current(), id);
    }

    @Operation(summary = "Approve or decline a renewal request",
            description = "Pharmacy login only, for a request at your own pharmacy. APPROVE writes a new prescription copied from the old one "
                    + "(newRxNumber is needed). DECLINE needs a decisionNote. expectedVersion must be the version you saw (409 if not).")
    @PreAuthorize("hasRole('PHARMACY')")
    @PostMapping("/{id}/decision")
    public RenewalResponse decide(@PathVariable("id") UUID id, @Valid @RequestBody RenewalDecisionRequest request) {
        return renewalService.decide(CurrentUser.current(), id, request);
    }
}
