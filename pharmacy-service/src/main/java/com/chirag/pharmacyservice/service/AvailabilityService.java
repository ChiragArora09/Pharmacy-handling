package com.chirag.pharmacyservice.service;

import com.chirag.pharmacyservice.dto.response.AvailabilityResponse;
import com.chirag.pharmacyservice.dto.response.PharmacyResponse;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.entity.PharmacyStock;
import com.chirag.pharmacyservice.entity.PharmacyStock.StockStatus;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.repository.PharmacyStockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

// "Who near me has this medicine?" Reads what each pharmacy last said about the drug (In stock or Low),
// keeps the active pharmacies within the radius, nearest first. Any logged-in person may ask.
// Later, availability-service takes over this job with a Redis copy of the same data.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AvailabilityService {

    static final int LIMIT = 20;

    private final PharmacyStockRepository stockRepository;
    private final PharmacyService pharmacyService;

    public List<AvailabilityResponse> search(String drugKey, double latitude, double longitude, double radiusKm) {
        if (drugKey == null || drugKey.isBlank()) {
            throw new BusinessRuleViolationException("drugKey is required. Look it up with GET /api/v1/medications in prescription-service.");
        }
        PharmacyService.checkPoint(latitude, longitude, radiusKm);
        String key = drugKey.trim().toLowerCase(Locale.ROOT);

        record Hit(PharmacyStock stock, double km) {
        }
        List<Hit> hits = stockRepository.findAvailable(key, EnumSet.of(StockStatus.IN_STOCK, StockStatus.LOW)).stream()
                .map(s -> new Hit(s, PharmacyService.distanceKm(latitude, longitude,
                        s.getPharmacy().getLatitude().doubleValue(), s.getPharmacy().getLongitude().doubleValue())))
                .filter(h -> h.km() <= radiusKm)
                .sorted(Comparator.comparingDouble(Hit::km))
                .limit(LIMIT).toList();
        if (hits.isEmpty()) {
            return List.of();
        }

        Map<UUID, Double> distances = new HashMap<>();
        hits.forEach(h -> distances.put(h.stock().getPharmacy().getPharmacyId(), Math.round(h.km() * 10.0) / 10.0));
        List<Pharmacy> pharmacies = hits.stream().map(h -> h.stock().getPharmacy()).toList();
        Map<UUID, PharmacyResponse> described = new HashMap<>();
        pharmacyService.toResponses(pharmacies, distances).forEach(r -> described.put(r.pharmacyId(), r));

        return hits.stream()
                .map(h -> new AvailabilityResponse(described.get(h.stock().getPharmacy().getPharmacyId()),
                        h.stock().getStockStatus(), h.stock().getUpdatedAt()))
                .toList();
    }
}
