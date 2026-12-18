package com.health.availabilityservice.search;

import com.health.availabilityservice.exception.BusinessRuleViolationException;
import com.health.availabilityservice.index.IndexUpdater;
import com.health.availabilityservice.index.Near;
import com.health.availabilityservice.index.SearchIndex;
import com.health.availabilityservice.index.StockEntry;
import com.health.common.events.PharmacyUpdatedEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// "Who near me has this medicine?" One radius query on the drug's geo index, then one lookup per pharmacy found.
// It only reads. It never touches MySQL, never creates a fill, and keeps no record of who asked.
//
//   Stock older than the freshness limit is shown as UNCONFIRMED (the pharmacy may have run out since).
//   Redis down: IndexUnavailableException goes up and the controller answers 503, never an empty list.
//   Index being rebuilt: the answer says REBUILDING.
@Service
public class SearchService {

    static final int LIMIT = 20;
    static final double MAX_RADIUS_KM = 25.0;

    private final SearchIndex index;
    private final Clock clock;
    private final Duration freshness;

    public SearchService(SearchIndex index, Clock clock,
                         @Value("${app.availability.freshness-minutes:1440}") long freshnessMinutes) {
        this.index = index;
        this.clock = clock;
        this.freshness = Duration.ofMinutes(freshnessMinutes);
    }

    public SearchResponse search(String drugKey, double latitude, double longitude, double radiusKm) {
        if (drugKey == null || drugKey.isBlank()) {
            throw new BusinessRuleViolationException("drugKey is required. Look it up with GET /api/v1/medications in prescription-service.");
        }
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BusinessRuleViolationException("latitude must be -90 to 90 and longitude -180 to 180");
        }
        if (radiusKm <= 0 || radiusKm > MAX_RADIUS_KM) {
            throw new BusinessRuleViolationException("radiusKm must be more than 0 and at most " + (int) MAX_RADIUS_KM);
        }
        String drug = IndexUpdater.normalize(drugKey);

        boolean ready = index.isReady();
        Instant now = clock.instant();
        List<SearchResponse.Result> results = new ArrayList<>();
        for (Near near : index.geoSearch(drug, longitude, latitude, radiusKm, LIMIT)) {
            UUID id = near.pharmacyId();
            PharmacyUpdatedEvent pharmacy = index.pharmacy(id).orElse(null);
            StockEntry stock = index.stockEntry(id, drug).orElse(null);
            // The index is updated in steps. A half-written entry is left out of this answer, not guessed.
            if (pharmacy == null || !pharmacy.active() || stock == null || !stock.hasStock()) {
                continue;
            }
            boolean fresh = Duration.between(stock.updatedAt(), now).compareTo(freshness) <= 0;
            OpeningHours.Today today = OpeningHours.today(pharmacy, clock);
            results.add(new SearchResponse.Result(id, pharmacy.name(), pharmacy.addressLine1(), pharmacy.addressLine2(),
                    pharmacy.city(), pharmacy.state(), pharmacy.pinCode(), pharmacy.phone(), pharmacy.latitude(), pharmacy.longitude(),
                    Math.round(near.distanceKm() * 10.0) / 10.0, pharmacy.open24Hours(), today.openNow(), today.text(),
                    fresh ? stock.status() : "UNCONFIRMED", stock.updatedAt().toString()));
        }
        return new SearchResponse(ready ? "READY" : "REBUILDING", radiusKm, results.size(), results);
    }
}
