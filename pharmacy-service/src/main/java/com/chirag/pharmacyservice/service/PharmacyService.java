package com.chirag.pharmacyservice.service;

import com.chirag.pharmacyservice.dto.response.PharmacyResponse;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.entity.PharmacyHours;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.exception.ResourceNotFoundException;
import com.chirag.pharmacyservice.repository.PharmacyHoursRepository;
import com.chirag.pharmacyservice.repository.PharmacyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

// The pharmacy directory: find a pharmacy by city or name, see its details and hours, or find the ones
// near a point. Any logged-in person may look; only active pharmacies are shown.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PharmacyService {

    static final int LIST_LIMIT = 50;
    static final int NEARBY_LIMIT = 20;
    static final double MAX_RADIUS_KM = 50.0;
    private static final double EARTH_RADIUS_KM = 6371.0;

    private final PharmacyRepository pharmacyRepository;
    private final PharmacyHoursRepository hoursRepository;
    private final Clock clock;

    // city and query are both optional. query matches part of the name, address or PIN code, in any letter case.
    public List<PharmacyResponse> list(String city, String query) {
        String c = blankToNull(city);
        String q = blankToNull(query);
        List<Pharmacy> found = c == null
                ? pharmacyRepository.findByActiveTrueOrderByNameAsc()
                : pharmacyRepository.findByActiveTrueAndCityIgnoreCaseOrderByNameAsc(c);
        List<Pharmacy> shown = found.stream()
                .filter(p -> q == null || matches(p, q.toLowerCase(Locale.ROOT)))
                .limit(LIST_LIMIT).toList();
        return toResponses(shown, null);
    }

    public PharmacyResponse get(UUID pharmacyId) {
        Pharmacy pharmacy = pharmacyRepository.findById(pharmacyId)
                .filter(Pharmacy::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy not found: " + pharmacyId));
        return toResponses(List.of(pharmacy), null).get(0);
    }

    // Pharmacies within radiusKm of the point, nearest first. Straight-line distance, so it is a guide, not a route.
    public List<PharmacyResponse> nearby(double latitude, double longitude, double radiusKm) {
        checkPoint(latitude, longitude, radiusKm);
        record Near(Pharmacy pharmacy, double km) {
        }
        List<Near> near = pharmacyRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(p -> new Near(p, distanceKm(latitude, longitude, p.getLatitude().doubleValue(), p.getLongitude().doubleValue())))
                .filter(n -> n.km() <= radiusKm)
                .sorted(Comparator.comparingDouble(Near::km))
                .limit(NEARBY_LIMIT).toList();
        Map<UUID, Double> distances = near.stream()
                .collect(Collectors.toMap(n -> n.pharmacy().getPharmacyId(), n -> Math.round(n.km() * 10.0) / 10.0));
        return toResponses(near.stream().map(Near::pharmacy).toList(), distances);
    }

    // ------------------------------------------------------------------ helpers

    // The same checks for every search around a point (also used by the medicine search).
    static void checkPoint(double latitude, double longitude, double radiusKm) {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BusinessRuleViolationException("latitude must be -90 to 90 and longitude -180 to 180");
        }
        if (radiusKm <= 0 || radiusKm > MAX_RADIUS_KM) {
            throw new BusinessRuleViolationException("radiusKm must be more than 0 and at most " + (int) MAX_RADIUS_KM);
        }
    }

    List<PharmacyResponse> toResponses(List<Pharmacy> pharmacies, Map<UUID, Double> distances) {
        if (pharmacies.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<PharmacyHours>> hoursById = hoursRepository
                .findByPharmacy_PharmacyIdIn(pharmacies.stream().map(Pharmacy::getPharmacyId).toList())
                .stream().collect(Collectors.groupingBy(h -> h.getPharmacy().getPharmacyId()));
        return pharmacies.stream().map(p -> {
            List<PharmacyHours> hours = hoursById.getOrDefault(p.getPharmacyId(), List.of()).stream()
                    .sorted(Comparator.comparing(PharmacyHours::getDayOfWeek)).toList();
            return new PharmacyResponse(
                    p.getPharmacyId(), p.getName(), p.getAddressLine1(), p.getAddressLine2(), p.getCity(), p.getState(),
                    p.getPinCode(), p.getPhone(), p.getLatitude(), p.getLongitude(), p.isOpen24Hours(),
                    isOpenNow(p, hours), distances == null ? null : distances.get(p.getPharmacyId()),
                    hours.stream().map(h -> new PharmacyResponse.Hours(h.getDayOfWeek(), h.getOpensAt(), h.getClosesAt())).toList());
        }).toList();
    }

    // Open now: a 24-hour pharmacy always; otherwise today's row (in the pharmacy's time zone) must cover this moment.
    boolean isOpenNow(Pharmacy pharmacy, List<PharmacyHours> hours) {
        if (pharmacy.isOpen24Hours()) {
            return true;
        }
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(ZoneId.of(pharmacy.getTimeZone())));
        DayOfWeek today = now.getDayOfWeek();
        LocalTime time = now.toLocalTime();
        return hours.stream().anyMatch(h -> h.getDayOfWeek() == today
                && !time.isBefore(h.getOpensAt()) && time.isBefore(h.getClosesAt()));
    }

    // Haversine: the distance over the earth's surface between two points.
    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static boolean matches(Pharmacy p, String q) {
        return contains(p.getName(), q) || contains(p.getAddressLine1(), q) || contains(p.getAddressLine2(), q)
                || contains(p.getPinCode(), q);
    }

    private static boolean contains(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
