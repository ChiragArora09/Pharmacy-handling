package com.health.pharmacyservice.service;

import com.health.common.events.EventTypes;
import com.health.common.events.PharmacyUpdatedEvent;
import com.health.common.events.Topics;
import com.health.pharmacyservice.dto.response.RepublishResponse;
import com.health.pharmacyservice.entity.Pharmacy;
import com.health.pharmacyservice.entity.PharmacyHours;
import com.health.pharmacyservice.entity.PharmacyStock;
import com.health.pharmacyservice.outbox.OutboxWriter;
import com.health.pharmacyservice.repository.PharmacyHoursRepository;
import com.health.pharmacyservice.repository.PharmacyRepository;
import com.health.pharmacyservice.repository.PharmacyStockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

// Sends the whole current state to Kafka again: one pharmacy.updated per pharmacy and one pharmacy.stock-updated per
// stock row. The events go through the outbox like every other event (same transaction, then the relay publishes them).
//
// Why it exists: the demo data was loaded by SQL, so it never produced events, and availability-service builds its
// search index only from events. Run it once after loading data, or after you want a fresh copy sent.
// Running it again is harmless: availability-service ignores an event that is not newer than what it holds.
@Service
@RequiredArgsConstructor
public class RepublishService {

    private final PharmacyRepository pharmacies;
    private final PharmacyHoursRepository hoursRepository;
    private final PharmacyStockRepository stockRepository;
    private final StockService stockService;
    private final OutboxWriter outbox;
    private final Clock clock;

    @Transactional
    public RepublishResponse republishAll() {
        List<Pharmacy> all = pharmacies.findAll();
        Map<UUID, List<PharmacyHours>> hoursById = all.isEmpty() ? Map.of()
                : hoursRepository.findByPharmacy_PharmacyIdIn(all.stream().map(Pharmacy::getPharmacyId).toList())
                .stream().collect(Collectors.groupingBy(h -> h.getPharmacy().getPharmacyId()));

        // The version of a pharmacy event is the time it is published (milliseconds). Events are written one after the
        // other, so a later event always has a bigger number, and a repeat is newer than the one before it.
        long version = clock.millis();
        for (Pharmacy pharmacy : all) {
            outbox.add(Topics.PHARMACY_UPDATED, EventTypes.PHARMACY_UPDATED, pharmacy.getPharmacyId().toString(), version,
                    toEvent(pharmacy, hoursById.getOrDefault(pharmacy.getPharmacyId(), List.of())));
        }

        List<PharmacyStock> rows = stockRepository.findAll();
        for (PharmacyStock row : rows) {
            stockService.publish(row);
        }
        return new RepublishResponse(all.size(), rows.size());
    }

    static PharmacyUpdatedEvent toEvent(Pharmacy p, List<PharmacyHours> hours) {
        List<PharmacyUpdatedEvent.Hours> days = hours.stream()
                .sorted(Comparator.comparing(PharmacyHours::getDayOfWeek))
                .map(h -> new PharmacyUpdatedEvent.Hours(h.getDayOfWeek().name(), h.getOpensAt().toString(), h.getClosesAt().toString()))
                .toList();
        return new PharmacyUpdatedEvent(p.getPharmacyId(), p.getName(), p.getAddressLine1(), p.getAddressLine2(), p.getCity(),
                p.getState(), p.getPinCode(), p.getPhone(), p.getLatitude().doubleValue(), p.getLongitude().doubleValue(),
                p.getTimeZone(), p.isOpen24Hours(), p.isActive(), days);
    }
}
