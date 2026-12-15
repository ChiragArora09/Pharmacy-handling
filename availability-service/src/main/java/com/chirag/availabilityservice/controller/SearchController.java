package com.chirag.availabilityservice.controller;

import com.chirag.availabilityservice.search.SearchResponse;
import com.chirag.availabilityservice.search.SearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Search", description = "Which pharmacies near a point have a medicine. Any logged-in person may ask.")
@RestController
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;

    @Operation(summary = "Pharmacies near a point that have a medicine",
            description = "Lists up to 20 pharmacies within radiusKm (default 5, at most 25), nearest first. Each one says IN_STOCK, LOW or "
                    + "UNCONFIRMED (the pharmacy has not confirmed its stock recently), with when it last confirmed, today's hours and whether "
                    + "it is open now. A pharmacy that says Out, or never said anything, is not listed. indexStatus is READY or REBUILDING: "
                    + "while REBUILDING a short list does not mean nobody has the medicine. 503 means try again. "
                    + "Stock is a hint from the pharmacy, so call before you go. The drugKey comes from GET /api/v1/medications in prescription-service.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/pharmacies")
    public SearchResponse search(
            @Parameter(description = "For example paracetamol:650mg:tablet") @RequestParam("drugKey") String drugKey,
            @Parameter(description = "For example 19.0596") @RequestParam("latitude") double latitude,
            @Parameter(description = "For example 72.8295") @RequestParam("longitude") double longitude,
            @RequestParam(value = "radiusKm", defaultValue = "5") double radiusKm) {
        return searchService.search(drugKey, latitude, longitude, radiusKm);
    }
}
