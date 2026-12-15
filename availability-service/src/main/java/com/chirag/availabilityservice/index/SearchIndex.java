package com.chirag.availabilityservice.index;

import com.chirag.common.events.PharmacyUpdatedEvent;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// The search index. Redis holds it in production (RedisSearchIndex); tests use a plain in-memory copy.
// It is a COPY of data that pharmacy-service owns, so losing it loses nothing: it is rebuilt from Kafka.
//
// Three kinds of data:
//   the pharmacy        its details and the version of the last update
//   the stock           per pharmacy, per drug: status, time, version
//   the geo index       per drug: the pharmacies that HAVE the drug (In stock or Low), by position
//
// Every method throws IndexUnavailableException when Redis cannot be reached.
public interface SearchIndex {

    // True once the index has been built from Kafka. Wiping Redis makes it false again, which starts a rebuild.
    boolean isReady();

    void markReady();

    Optional<Long> pharmacyVersion(UUID pharmacyId);

    Optional<PharmacyUpdatedEvent> pharmacy(UUID pharmacyId);

    void savePharmacy(UUID pharmacyId, PharmacyUpdatedEvent pharmacy, long version);

    Optional<StockEntry> stockEntry(UUID pharmacyId, String drugKey);

    // Every drug this pharmacy has said something about, by drug key.
    Map<String, StockEntry> stockOf(UUID pharmacyId);

    void saveStock(UUID pharmacyId, String drugKey, StockEntry entry);

    void geoAdd(String drugKey, UUID pharmacyId, double longitude, double latitude);

    void geoRemove(String drugKey, UUID pharmacyId);

    // Pharmacies within radiusKm of the point that are in this drug's geo index, nearest first, at most limit.
    List<Near> geoSearch(String drugKey, double longitude, double latitude, double radiusKm, int limit);
}
