package com.chirag.prescriptionservice.controller;

import com.chirag.prescriptionservice.dto.request.CreateMedicationRequest;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.dto.response.PageResponse;
import com.chirag.prescriptionservice.service.MedicationService;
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

@Tag(name = "Medications", description = "The medication catalogue")
@RestController
@RequestMapping("/api/v1/medications")
@RequiredArgsConstructor
public class MedicationController {

    private final MedicationService medicationService;

    @Operation(summary = "Add a medication",
            description = "Pharmacy login only. productCode, name, genericName, strength and form are required. "
                    + "The database builds the drugKey from genericName, strength and form.")
    @PreAuthorize("hasRole('PHARMACY')")
    @PostMapping
    public ResponseEntity<MedicationResponse> create(@Valid @RequestBody CreateMedicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(medicationService.create(request));
    }

    @Operation(summary = "Get one medication")
    @GetMapping("/{id}")
    public MedicationResponse getById(@PathVariable("id") Long id) {
        return medicationService.getById(id);
    }

    @Operation(summary = "Search medications",
            description = "Finds part of a brand name or a generic name, in any letter case. "
                    + "Without a query it lists everything. The answer is one page.")
    @GetMapping
    public PageResponse<MedicationResponse> search(
            @Parameter(description = "Part of a brand or generic name, for example dolo or paracetamol")
            @RequestParam(value = "query", required = false) String query,
            @Parameter(description = "Page number, starting at 0")
            @RequestParam(value = "page", defaultValue = "0") int page,
            @Parameter(description = "Page size, 1 to 100")
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return medicationService.search(query, page, size);
    }
}
