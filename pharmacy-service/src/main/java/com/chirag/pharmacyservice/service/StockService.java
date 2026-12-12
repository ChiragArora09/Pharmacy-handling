package com.chirag.pharmacyservice.service;

import com.chirag.common.events.EventTypes;
import com.chirag.common.events.StockUpdatedEvent;
import com.chirag.common.events.Topics;
import com.chirag.common.security.CurrentUser;
import com.chirag.pharmacyservice.client.PrescriptionClient;
import com.chirag.pharmacyservice.dto.request.SetStockRequest;
import com.chirag.pharmacyservice.dto.response.StockResponse;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.entity.PharmacyStock;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.exception.ConflictException;
import com.chirag.pharmacyservice.exception.ResourceNotFoundException;
import com.chirag.pharmacyservice.mapper.FillMapper;
import com.chirag.pharmacyservice.outbox.OutboxWriter;
import com.chirag.pharmacyservice.repository.PharmacyRepository;
import com.chirag.pharmacyservice.repository.PharmacyStockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// What a pharmacy says about its stock: In stock, Low or Out, per drug.
//
//   The drug key must exist in the prescription-service catalog (generic name, strength, form).
//   Every change adds 1 to the version and refreshes the "last confirmed" time, even when the status is
//   the same (the pharmacy is confirming it again). A stale version gets a 409.
//   A pharmacy sees and changes only its own stock.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockService {

    private final PharmacyStockRepository stockRepository;
    private final PharmacyRepository pharmacyRepository;
    private final PrescriptionClient prescriptionClient;
    private final OutboxWriter outbox;
    private final Clock clock;

    public List<StockResponse> list(CurrentUser pharmacy) {
        requirePharmacy(pharmacy);
        return stockRepository.findByPharmacy_PharmacyIdOrderByDrugKeyAsc(pharmacy.pharmacyId())
                .stream().map(FillMapper::toResponse).toList();
    }

    @Transactional
    public StockResponse set(CurrentUser pharmacy, SetStockRequest request) {
        requirePharmacy(pharmacy);
        String drugKey = request.drugKey().trim();
        if (!prescriptionClient.drugKeyExists(drugKey)) {
            throw new BusinessRuleViolationException("No medication in the catalogue has the drug key '" + drugKey
                    + "'. Look it up with GET /api/v1/medications in prescription-service.");
        }

        Optional<PharmacyStock> existing = stockRepository.findByPharmacy_PharmacyIdAndDrugKey(pharmacy.pharmacyId(), drugKey);
        LocalDateTime now = LocalDateTime.now(clock);

        if (existing.isEmpty()) {
            if (request.expectedVersion() != null) {
                throw new ConflictException("This pharmacy has no stock entry for '" + drugKey
                        + "' yet. Leave expectedVersion out the first time.");
            }
            Pharmacy owner = pharmacyRepository.findById(pharmacy.pharmacyId())
                    .orElseThrow(() -> new ResourceNotFoundException("Pharmacy not found: " + pharmacy.pharmacyId()));
            PharmacyStock created = stockRepository.saveAndFlush(PharmacyStock.builder()
                    .pharmacy(owner).drugKey(drugKey).stockStatus(request.stockStatus()).updatedAt(now).build());
            publish(created);
            return FillMapper.toResponse(created);
        }

        PharmacyStock stock = existing.get();
        if (request.expectedVersion() == null) {
            throw new BusinessRuleViolationException("expectedVersion is required: the stock entry exists already (version "
                    + stock.getVersion() + ")");
        }
        if (!stock.getVersion().equals(request.expectedVersion())) {
            throw new ConflictException("This stock entry was changed by someone else. Reload it and try again. "
                    + "Its version is now " + stock.getVersion() + ".");
        }
        stock.setStockStatus(request.stockStatus());
        stock.setUpdatedAt(now);
        PharmacyStock saved = stockRepository.saveAndFlush(stock);
        publish(saved);
        return FillMapper.toResponse(saved);
    }

    // Every change, even a repeat of the same status, writes a pharmacy.stock-updated event to the outbox (same transaction).
    // The key is the pharmacy and the drug, so the latest event per pharmacy and drug can be kept (the topic is compacted).
    private void publish(PharmacyStock stock) {
        UUID pharmacyId = stock.getPharmacy().getPharmacyId();
        StockUpdatedEvent event = new StockUpdatedEvent(pharmacyId, stock.getDrugKey(), stock.getStockStatus().name(),
                stock.getUpdatedAt().atZone(clock.getZone()).toInstant().toString());
        long version = stock.getVersion() == null ? 0L : stock.getVersion();
        outbox.add(Topics.STOCK_UPDATED, EventTypes.STOCK_UPDATED, pharmacyId + "|" + stock.getDrugKey(), version, event);
    }

    // Many drugs in one call: all are saved or none (one transaction). Each item follows the same version rule as set().
    @Transactional
    public List<StockResponse> setAll(CurrentUser pharmacy, List<SetStockRequest> items) {
        requirePharmacy(pharmacy);
        Set<String> seen = new HashSet<>();
        for (SetStockRequest item : items) {
            if (!seen.add(item.drugKey().trim())) {
                throw new BusinessRuleViolationException("The drug key '" + item.drugKey().trim() + "' appears twice in this request");
            }
        }
        return items.stream().map(item -> set(pharmacy, item)).toList();
    }

    private static void requirePharmacy(CurrentUser user) {
        if (!user.isPharmacy()) {
            throw new AccessDeniedException("Only a pharmacy can see or change stock.");
        }
    }
}
