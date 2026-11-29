package com.chirag.pharmacyservice.controller;

import com.chirag.common.security.CurrentUser;
import com.chirag.pharmacyservice.dto.request.BulkStockRequest;
import com.chirag.pharmacyservice.dto.request.SetStockRequest;
import com.chirag.pharmacyservice.dto.response.StockResponse;
import com.chirag.pharmacyservice.service.StockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Stock", description = "What a pharmacy says it has: In stock, Low or Out. A pharmacy sees and changes only its own.")
@RestController
@RequestMapping("/api/v1/stock")
@RequiredArgsConstructor
public class StockController {

    private final StockService stockService;

    @Operation(summary = "List my pharmacy's stock", description = "Pharmacy login only. Each row has a version and the time it was last confirmed.")
    @PreAuthorize("hasRole('PHARMACY')")
    @GetMapping
    public List<StockResponse> list() {
        return stockService.list(CurrentUser.current());
    }

    @Operation(summary = "Set the stock status of one drug",
            description = "Pharmacy login only. The drugKey must exist in the prescription-service catalogue. "
                    + "Leave expectedVersion out the first time; after that send the version you saw. "
                    + "A stale version gets 409. Every change adds 1 to the version.")
    @PreAuthorize("hasRole('PHARMACY')")
    @PutMapping
    public StockResponse set(@Valid @RequestBody SetStockRequest request) {
        return stockService.set(CurrentUser.current(), request);
    }

    @Operation(summary = "Set the stock status of many drugs at once",
            description = "Pharmacy login only. Up to 50 items, each like the single call. All are saved or none: "
                    + "one bad item (unknown drug key, stale version) cancels the whole request.")
    @PreAuthorize("hasRole('PHARMACY')")
    @PutMapping("/bulk")
    public List<StockResponse> setBulk(@Valid @RequestBody BulkStockRequest request) {
        return stockService.setAll(CurrentUser.current(), request.items());
    }
}
