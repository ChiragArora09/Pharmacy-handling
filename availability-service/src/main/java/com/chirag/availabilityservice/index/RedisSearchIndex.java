package com.chirag.availabilityservice.index;

import com.chirag.availabilityservice.exception.IndexUnavailableException;
import com.chirag.common.events.PharmacyUpdatedEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataAccessException;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

// The search index in Redis. The keys:
//
//   avail:ready               "1" once the index has been built from Kafka (gone when Redis is wiped)
//   avail:pharm:{id}          hash: json (the pharmacy), version
//   avail:stock:{id}          hash: drugKey -> "STATUS|updatedAt|version"
//   avail:geo:{drugKey}       geo set: members are pharmacy ids, only pharmacies that have the drug
//
// Redis down or slow becomes IndexUnavailableException, so a search says "try again" and never "nobody has it".
@Component
public class RedisSearchIndex implements SearchIndex {

    private static final String READY = "avail:ready";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public RedisSearchIndex(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean isReady() {
        return call(() -> Boolean.TRUE.equals(redis.hasKey(READY)));
    }

    @Override
    public void markReady() {
        call(() -> {
            redis.opsForValue().set(READY, "1");
            return null;
        });
    }

    @Override
    public Optional<Long> pharmacyVersion(UUID pharmacyId) {
        return call(() -> {
            Object value = redis.opsForHash().get(pharmKey(pharmacyId), "version");
            return value == null ? Optional.<Long>empty() : Optional.of(Long.parseLong(value.toString()));
        });
    }

    @Override
    public Optional<PharmacyUpdatedEvent> pharmacy(UUID pharmacyId) {
        return call(() -> {
            Object json = redis.opsForHash().get(pharmKey(pharmacyId), "json");
            if (json == null) {
                return Optional.<PharmacyUpdatedEvent>empty();
            }
            try {
                return Optional.of(mapper.readValue(json.toString(), PharmacyUpdatedEvent.class));
            } catch (JsonProcessingException e) {
                // A damaged entry is treated as missing. The next pharmacy.updated event replaces it.
                return Optional.<PharmacyUpdatedEvent>empty();
            }
        });
    }

    @Override
    public void savePharmacy(UUID pharmacyId, PharmacyUpdatedEvent pharmacy, long version) {
        String json;
        try {
            json = mapper.writeValueAsString(pharmacy);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The pharmacy could not be written as JSON: " + e.getMessage(), e);
        }
        call(() -> {
            Map<String, String> fields = new HashMap<>();
            fields.put("json", json);
            fields.put("version", Long.toString(version));
            redis.opsForHash().putAll(pharmKey(pharmacyId), fields);
            return null;
        });
    }

    @Override
    public Optional<StockEntry> stockEntry(UUID pharmacyId, String drugKey) {
        return call(() -> {
            Object text = redis.opsForHash().get(stockKey(pharmacyId), drugKey);
            return text == null ? Optional.<StockEntry>empty() : Optional.of(StockEntry.parse(text.toString()));
        });
    }

    @Override
    public Map<String, StockEntry> stockOf(UUID pharmacyId) {
        return call(() -> {
            Map<String, StockEntry> result = new HashMap<>();
            redis.opsForHash().entries(stockKey(pharmacyId))
                    .forEach((drug, text) -> result.put(drug.toString(), StockEntry.parse(text.toString())));
            return result;
        });
    }

    @Override
    public void saveStock(UUID pharmacyId, String drugKey, StockEntry entry) {
        call(() -> {
            redis.opsForHash().put(stockKey(pharmacyId), drugKey, entry.toText());
            return null;
        });
    }

    @Override
    public void geoAdd(String drugKey, UUID pharmacyId, double longitude, double latitude) {
        call(() -> {
            redis.opsForGeo().add(geoKey(drugKey), new Point(longitude, latitude), pharmacyId.toString());
            return null;
        });
    }

    @Override
    public void geoRemove(String drugKey, UUID pharmacyId) {
        call(() -> {
            redis.opsForGeo().remove(geoKey(drugKey), pharmacyId.toString());
            return null;
        });
    }

    @Override
    public List<Near> geoSearch(String drugKey, double longitude, double latitude, double radiusKm, int limit) {
        return call(() -> {
            GeoResults<GeoLocation<String>> found = redis.opsForGeo().search(geoKey(drugKey),
                    GeoReference.fromCoordinate(longitude, latitude),
                    new Distance(radiusKm, Metrics.KILOMETERS),
                    GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().sortAscending().limit(limit));
            List<Near> result = new ArrayList<>();
            if (found != null) {
                for (GeoResult<GeoLocation<String>> hit : found.getContent()) {
                    result.add(new Near(UUID.fromString(hit.getContent().getName()), hit.getDistance().getValue()));
                }
            }
            return result;
        });
    }

    private static String pharmKey(UUID id) {
        return "avail:pharm:" + id;
    }

    private static String stockKey(UUID id) {
        return "avail:stock:" + id;
    }

    private static String geoKey(String drugKey) {
        return "avail:geo:" + drugKey;
    }

    private static <T> T call(Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException e) {
            throw new IndexUnavailableException("Redis did not answer: " + e.getMessage(), e);
        }
    }
}
