package com.health.availabilityservice.index;

import com.health.common.events.EventCodec;
import com.health.common.events.EventEnvelope;
import com.health.common.events.NonRetryableEventException;
import com.health.common.events.PharmacyUpdatedEvent;
import com.health.common.events.StockUpdatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// Keeps the search index in step with the events. The two kinds of event arrive on two topics in no fixed order,
// so each one stores what it knows and adds the pharmacy to a drug's geo index only when it knows BOTH where the
// pharmacy is and that it has the drug.
//
//   stock event      Saves the status. In stock or Low and the pharmacy is known and active: add to the drug's geo index.
//                    Out: remove it.
//   pharmacy event   Saves the details. Then, for every drug the pharmacy has in stock: add (or move) it in the geo
//                    index. If the pharmacy is inactive: remove it from all of them.
//
// An event whose version is not newer than the one already held is ignored. That makes a repeat harmless and stops a late,
// old event from turning Out back into In stock.
//
// The two methods are synchronized: the Kafka listeners and the rebuild run on different threads, and a stock event and a
// pharmacy event for the same pharmacy must not pass each other half way (each would think the other part is missing).
@Service
public class IndexUpdater {

    public enum Outcome {
        APPLIED, STALE
    }

    private static final Logger log = LoggerFactory.getLogger(IndexUpdater.class);
    private static final Set<String> STATUSES = Set.of("IN_STOCK", "LOW", "OUT");

    private final SearchIndex index;
    private final EventCodec codec;

    public IndexUpdater(SearchIndex index, EventCodec codec) {
        this.index = index;
        this.codec = codec;
    }

    // ------------------------------------------------------------------ from JSON (consumers and rebuild)

    // Throws NonRetryableEventException for an event that can never be applied. Redis trouble (IndexUnavailableException)
    // is not caught here, so the consumer tries again.
    public Outcome applyStockJson(String json) {
        EventEnvelope<StockUpdatedEvent> event = codec.fromJson(json, StockUpdatedEvent.class);
        return applyStock(event.aggregateVersion(), event.payload());
    }

    public Outcome applyPharmacyJson(String json) {
        EventEnvelope<PharmacyUpdatedEvent> event = codec.fromJson(json, PharmacyUpdatedEvent.class);
        return applyPharmacy(event.aggregateVersion(), event.payload());
    }

    // ------------------------------------------------------------------ the rules

    public synchronized Outcome applyStock(long version, StockUpdatedEvent event) {
        if (event.pharmacyId() == null || event.drugKey() == null || event.drugKey().isBlank()
                || event.stockStatus() == null || !STATUSES.contains(event.stockStatus()) || event.updatedAt() == null) {
            throw new NonRetryableEventException("The stock event is missing a field or has an unknown status");
        }
        Instant updatedAt;
        try {
            updatedAt = Instant.parse(event.updatedAt());
        } catch (DateTimeParseException e) {
            throw new NonRetryableEventException("The stock event has a time that cannot be read: " + event.updatedAt(), e);
        }
        String drug = normalize(event.drugKey());
        UUID pharmacyId = event.pharmacyId();

        StockEntry held = index.stockEntry(pharmacyId, drug).orElse(null);
        if (held != null && version <= held.version()) {
            return Outcome.STALE;
        }
        StockEntry entry = new StockEntry(event.stockStatus(), updatedAt, version);
        index.saveStock(pharmacyId, drug, entry);

        if (!entry.hasStock()) {
            index.geoRemove(drug, pharmacyId);
        } else {
            PharmacyUpdatedEvent pharmacy = index.pharmacy(pharmacyId).orElse(null);
            if (pharmacy != null && pharmacy.active()) {
                index.geoAdd(drug, pharmacyId, pharmacy.longitude(), pharmacy.latitude());
            }
            // No pharmacy yet: the geo entry is added when its pharmacy.updated event arrives.
        }
        log.info("Stock of {} at pharmacy {}: {} (version {})", drug, pharmacyId, entry.status(), version);
        return Outcome.APPLIED;
    }

    public synchronized Outcome applyPharmacy(long version, PharmacyUpdatedEvent event) {
        if (event.pharmacyId() == null || event.name() == null || event.timeZone() == null
                || event.latitude() < -90 || event.latitude() > 90 || event.longitude() < -180 || event.longitude() > 180) {
            throw new NonRetryableEventException("The pharmacy event is missing a field or has a position that does not exist");
        }
        UUID pharmacyId = event.pharmacyId();
        Long held = index.pharmacyVersion(pharmacyId).orElse(null);
        if (held != null && version <= held) {
            return Outcome.STALE;
        }
        index.savePharmacy(pharmacyId, event, version);

        for (Map.Entry<String, StockEntry> drug : index.stockOf(pharmacyId).entrySet()) {
            if (event.active() && drug.getValue().hasStock()) {
                index.geoAdd(drug.getKey(), pharmacyId, event.longitude(), event.latitude());
            } else {
                index.geoRemove(drug.getKey(), pharmacyId);
            }
        }
        log.info("Pharmacy {} ({}) saved, active={} (version {})", event.name(), pharmacyId, event.active(), version);
        return Outcome.APPLIED;
    }

    // One spelling per drug key, so a search finds what a pharmacy set whatever the letter case.
    public static String normalize(String drugKey) {
        return drugKey.trim().toLowerCase(Locale.ROOT);
    }
}
