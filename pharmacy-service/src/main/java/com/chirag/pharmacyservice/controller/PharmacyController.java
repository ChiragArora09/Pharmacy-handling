package com.chirag.pharmacyservice.controller;

import com.chirag.pharmacyservice.dto.response.PharmacyResponse;
import com.chirag.pharmacyservice.service.PharmacyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Pharmacies", description = "The pharmacy directory. Any logged-in person can look.")
@RestController
@RequestMapping("/api/v1/pharmacies")
@RequiredArgsConstructor
public class PharmacyController {

    private final PharmacyService pharmacyService;

    @Operation(summary = "List pharmacies",
            description = "Optional filters: city (exact name, any letter case) and query (part of the name, address or PIN code). "
                    + "Sorted by name, at most 50. Each one shows its weekly hours and whether it is open now.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public List<PharmacyResponse> list(
            @Parameter(description = "For example Mumbai") @RequestParam(value = "city", required = false) String city,
            @Parameter(description = "For example krupa or 400050") @RequestParam(value = "query", required = false) String query) {
        return pharmacyService.list(city, query);
    }

    @Operation(summary = "Pharmacies near a point",
            description = "Nearest first, at most 20, within radiusKm (default 10, at most 50). Distance is in a straight line.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/nearby")
    public List<PharmacyResponse> nearby(
            @Parameter(description = "For example 19.0596") @RequestParam("latitude") double latitude,
            @Parameter(description = "For example 72.8295") @RequestParam("longitude") double longitude,
            @RequestParam(value = "radiusKm", defaultValue = "10") double radiusKm) {
        return pharmacyService.nearby(latitude, longitude, radiusKm);
    }

    @Operation(summary = "Get one pharmacy", description = "404 when it does not exist or is not active.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public PharmacyResponse getById(@PathVariable("id") UUID id) {
        return pharmacyService.get(id);
    }
}
