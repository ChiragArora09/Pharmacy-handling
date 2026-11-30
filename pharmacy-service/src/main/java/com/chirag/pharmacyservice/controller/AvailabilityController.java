package com.chirag.pharmacyservice.controller;

import com.chirag.pharmacyservice.dto.response.AvailabilityResponse;
import com.chirag.pharmacyservice.service.AvailabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Availability", description = "Which pharmacies near a point have a medicine. Any logged-in person may ask.")
@RestController
@RequestMapping("/api/v1/availability")
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    @Operation(summary = "Pharmacies near a point that have a medicine",
            description = "Lists pharmacies within radiusKm (default 10, at most 50) that say the medicine is In stock or Low, "
                    + "nearest first, at most 20. A pharmacy that says Out, or never said anything, is not listed. "
                    + "Each row shows when the pharmacy last confirmed. The drugKey comes from GET /api/v1/medications in prescription-service.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public List<AvailabilityResponse> search(
            @Parameter(description = "For example paracetamol:650mg:tablet") @RequestParam("drugKey") String drugKey,
            @Parameter(description = "For example 19.0596") @RequestParam("latitude") double latitude,
            @Parameter(description = "For example 72.8295") @RequestParam("longitude") double longitude,
            @RequestParam(value = "radiusKm", defaultValue = "10") double radiusKm) {
        return availabilityService.search(drugKey, latitude, longitude, radiusKm);
    }
}
