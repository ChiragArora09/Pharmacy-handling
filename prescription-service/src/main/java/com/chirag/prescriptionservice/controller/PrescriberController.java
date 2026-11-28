package com.chirag.prescriptionservice.controller;

import com.chirag.prescriptionservice.dto.request.CreatePrescriberRequest;
import com.chirag.prescriptionservice.dto.response.PrescriberResponse;
import com.chirag.prescriptionservice.service.PrescriberService;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Prescribers", description = "Doctors who write prescriptions")
@RestController
@RequestMapping("/api/v1/prescribers")
@RequiredArgsConstructor
public class PrescriberController {

    private final PrescriberService prescriberService;

    @Operation(summary = "Add a doctor", description = "Pharmacy login only.")
    @PreAuthorize("hasRole('PHARMACY')")
    @PostMapping
    public ResponseEntity<PrescriberResponse> create(@Valid @RequestBody CreatePrescriberRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(prescriberService.create(request));
    }

    @Operation(summary = "Get one doctor")
    @GetMapping("/{id}")
    public PrescriberResponse getById(@PathVariable("id") Long id) {
        return prescriberService.getById(id);
    }

    @Operation(summary = "List all doctors")
    @GetMapping
    public List<PrescriberResponse> getAll() {
        return prescriberService.getAll();
    }
}
