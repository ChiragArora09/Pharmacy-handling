package com.health.availabilityservice.index;

import com.health.availabilityservice.exception.IndexUnavailableException;
import com.health.common.events.PharmacyUpdatedEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// A plain-memory copy of the search index for tests (no Redis needed). down() makes every call fail like a Redis outage,
// and wipe() empties it like FLUSHALL.
public class InMemorySearchIndex implements SearchIndex {

    private record Point(double longitude, double latitude) {
    }

    private boolean ready;
    private boolean down;
    private final Map<UUID, PharmacyUpdatedEvent> pharmacies = new HashMap<>();
    private final Map<UUID, Long> versions = new HashMap<>();
    private final Map<UUID, Map<String, StockEntry>> stock = new HashMap<>();
    private final Map<String, Map<UUID, Point>> geo = new HashMap<>();

    public void down(boolean value) {
        this.down = value;
    }

    public void wipe() {
        ready = false;
        pharmacies.clear();
        versions.clear();
        stock.clear();
        geo.clear();
    }

    // For assertions: is this pharmacy in the drug's geo index?
    public boolean inGeo(String drugKey, UUID pharmacyId) {
        return geo.getOrDefault(drugKey, Map.of()).containsKey(pharmacyId);
    }

    private void check() {
        if (down) {
            throw new IndexUnavailableException("Redis is down (test)", null);
        }
    }

    @Override
    public boolean isReady() {
        check();
        return ready;
    }

    @Override
    public void markReady() {
        check();
        ready = true;
    }

    @Override
    public Optional<Long> pharmacyVersion(UUID pharmacyId) {
        check();
        return Optional.ofNullable(versions.get(pharmacyId));
    }

    @Override
    public Optional<PharmacyUpdatedEvent> pharmacy(UUID pharmacyId) {
        check();
        return Optional.ofNullable(pharmacies.get(pharmacyId));
    }

    @Override
    public void savePharmacy(UUID pharmacyId, PharmacyUpdatedEvent pharmacy, long version) {
        check();
        pharmacies.put(pharmacyId, pharmacy);
        versions.put(pharmacyId, version);
    }

    @Override
    public Optional<StockEntry> stockEntry(UUID pharmacyId, String drugKey) {
        check();
        return Optional.ofNullable(stock.getOrDefault(pharmacyId, Map.of()).get(drugKey));
    }

    @Override
    public Map<String, StockEntry> stockOf(UUID pharmacyId) {
        check();
        return new LinkedHashMap<>(stock.getOrDefault(pharmacyId, Map.of()));
    }

    @Override
    public void saveStock(UUID pharmacyId, String drugKey, StockEntry entry) {
        check();
        stock.computeIfAbsent(pharmacyId, k -> new HashMap<>()).put(drugKey, entry);
    }

    @Override
    public void geoAdd(String drugKey, UUID pharmacyId, double longitude, double latitude) {
        check();
        geo.computeIfAbsent(drugKey, k -> new HashMap<>()).put(pharmacyId, new Point(longitude, latitude));
    }

    @Override
    public void geoRemove(String drugKey, UUID pharmacyId) {
        check();
        geo.getOrDefault(drugKey, new HashMap<>()).remove(pharmacyId);
    }

    @Override
    public List<Near> geoSearch(String drugKey, double longitude, double latitude, double radiusKm, int limit) {
        check();
        List<Near> found = new ArrayList<>();
        geo.getOrDefault(drugKey, Map.of()).forEach((id, p) -> {
            double km = haversine(latitude, longitude, p.latitude(), p.longitude());
            if (km <= radiusKm) {
                found.add(new Near(id, km));
            }
        });
        found.sort(Comparator.comparingDouble(Near::distanceKm));
        return found.size() > limit ? found.subList(0, limit) : found;
    }

    private static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
