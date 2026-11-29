package com.chirag.pharmacyservice.service;

import com.chirag.pharmacyservice.dto.response.PharmacyResponse;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.entity.PharmacyHours;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.exception.ResourceNotFoundException;
import com.chirag.pharmacyservice.repository.PharmacyHoursRepository;
import com.chirag.pharmacyservice.repository.PharmacyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// "Now" is Friday 27 Nov 2026, 10:00 in India (04:30 UTC).
class PharmacyServiceTest {

    private static final UUID MUMBAI_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID BENGALURU_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");
    private static final UUID HOSPITAL_ID = UUID.fromString("10000000-0000-4000-8000-000000000009");
    private static final UUID CLOSED_ID = UUID.fromString("10000000-0000-4000-8000-000000000010");

    private PharmacyRepository pharmacies;
    private PharmacyHoursRepository hours;
    private PharmacyService service;
    private Pharmacy mumbai;
    private Pharmacy bengaluru;
    private Pharmacy hospital;
    private Pharmacy closed;

    @BeforeEach
    void setUp() {
        pharmacies = mock(PharmacyRepository.class);
        hours = mock(PharmacyHoursRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        service = new PharmacyService(pharmacies, hours, clock);

        mumbai = pharmacy(MUMBAI_ID, "Sai Krupa Chemists & Druggists", "Mumbai", "19.0760", "72.8777", false, true, "400050");
        bengaluru = pharmacy(BENGALURU_ID, "Namma Medicals", "Bengaluru", "12.9716", "77.5946", false, true, "560001");
        hospital = pharmacy(HOSPITAL_ID, "City Hospital Pharmacy", "Mumbai", "19.0800", "72.8800", true, true, "400051");
        closed = pharmacy(CLOSED_ID, "Closed Chemist", "Mumbai", "19.0900", "72.8900", false, false, "400052");

        when(pharmacies.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(hospital, bengaluru, mumbai));
        when(pharmacies.findByActiveTrueAndCityIgnoreCaseOrderByNameAsc("mumbai")).thenReturn(List.of(hospital, mumbai));
        when(hours.findByPharmacy_PharmacyIdIn(any())).thenReturn(List.of(
                // Mumbai: open Monday to Saturday 09:00 to 21:00 (so open on this Friday at 10:00).
                hoursRow(mumbai, DayOfWeek.FRIDAY, 9, 21), hoursRow(mumbai, DayOfWeek.MONDAY, 9, 21),
                // Bengaluru: Friday 11:00 to 20:00 (not open yet at 10:00).
                hoursRow(bengaluru, DayOfWeek.FRIDAY, 11, 20)));
    }

    private Pharmacy pharmacy(UUID id, String name, String city, String lat, String lon, boolean open24, boolean active, String pin) {
        return Pharmacy.builder().pharmacyId(id).name(name).city(city).state("State").pinCode(pin)
                .addressLine1("1 Main Road").latitude(new BigDecimal(lat)).longitude(new BigDecimal(lon))
                .timeZone("Asia/Kolkata").open24Hours(open24).active(active).build();
    }

    private PharmacyHours hoursRow(Pharmacy p, DayOfWeek day, int from, int to) {
        return PharmacyHours.builder().pharmacy(p).dayOfWeek(day).opensAt(LocalTime.of(from, 0)).closesAt(LocalTime.of(to, 0)).build();
    }

    @Test
    void list_showsAllActivePharmacies_withOpenNowWorkedOutInTheirOwnTimeZone() {
        List<PharmacyResponse> r = service.list(null, null);

        assertThat(r).extracting(PharmacyResponse::name)
                .containsExactly("City Hospital Pharmacy", "Namma Medicals", "Sai Krupa Chemists & Druggists");
        assertThat(r.get(0).openNow()).isTrue();   // 24 hours
        assertThat(r.get(1).openNow()).isFalse();  // opens at 11:00
        assertThat(r.get(2).openNow()).isTrue();   // 09:00 to 21:00
        assertThat(r.get(2).hours()).extracting(PharmacyResponse.Hours::day)
                .containsExactly(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
        assertThat(r.get(0).hours()).isEmpty();
    }

    @Test
    void list_byCity_ignoresLetterCase() {
        assertThat(service.list("mumbai", null)).hasSize(2);
        assertThat(service.list(" mumbai ", "  ")).hasSize(2);
    }

    @Test
    void list_byQuery_matchesNameOrPinCode() {
        assertThat(service.list(null, "KRUPA")).extracting(PharmacyResponse::pharmacyId).containsExactly(MUMBAI_ID);
        assertThat(service.list(null, "560001")).extracting(PharmacyResponse::pharmacyId).containsExactly(BENGALURU_ID);
        assertThat(service.list(null, "nothing like this")).isEmpty();
    }

    @Test
    void aPharmacyClosesAtItsClosingTime_andIsClosedOnADayWithoutARow() {
        PharmacyHours friday9to10 = hoursRow(mumbai, DayOfWeek.FRIDAY, 8, 10);
        // 10:00 is the closing time itself: closed.
        assertThat(service.isOpenNow(mumbai, List.of(friday9to10))).isFalse();
        assertThat(service.isOpenNow(mumbai, List.of(hoursRow(mumbai, DayOfWeek.SATURDAY, 8, 22)))).isFalse();
        assertThat(service.isOpenNow(mumbai, List.of())).isFalse();
    }

    @Test
    void get_returnsAnActivePharmacy_andHidesAnInactiveOrUnknownOne() {
        when(pharmacies.findById(MUMBAI_ID)).thenReturn(Optional.of(mumbai));
        when(pharmacies.findById(CLOSED_ID)).thenReturn(Optional.of(closed));
        when(pharmacies.findById(UUID.fromString("10000000-0000-4000-8000-000000000099"))).thenReturn(Optional.empty());

        assertThat(service.get(MUMBAI_ID).name()).startsWith("Sai Krupa");
        assertThatThrownBy(() -> service.get(CLOSED_ID)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.get(UUID.fromString("10000000-0000-4000-8000-000000000099")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void nearby_sortsNearestFirst_withDistances_andLeavesOutFarOnes() {
        // A point in Bandra, Mumbai: the two Mumbai pharmacies are a few km away, Bengaluru is about 840 km away.
        List<PharmacyResponse> r = service.nearby(19.0596, 72.8295, 10);

        assertThat(r).extracting(PharmacyResponse::pharmacyId).containsExactly(MUMBAI_ID, HOSPITAL_ID);
        assertThat(r.get(0).distanceKm()).isLessThan(r.get(1).distanceKm());
        assertThat(r.get(0).distanceKm()).isBetween(4.5, 6.0);
    }

    @Test
    void nearby_aWideRadiusStillStopsAtFiftyKm() {
        assertThatThrownBy(() -> service.nearby(19.0, 72.8, 51)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.nearby(19.0, 72.8, 0)).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void nearby_refusesAPointThatIsNotOnEarth() {
        assertThatThrownBy(() -> service.nearby(95, 72.8, 5)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.nearby(19, 200, 5)).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void theDistanceFormula_getsMumbaiToBengaluruRight() {
        // About 845 km in a straight line.
        assertThat(PharmacyService.distanceKm(19.0760, 72.8777, 12.9716, 77.5946)).isBetween(830.0, 860.0);
        assertThat(PharmacyService.distanceKm(19.0, 72.8, 19.0, 72.8)).isZero();
    }
}
