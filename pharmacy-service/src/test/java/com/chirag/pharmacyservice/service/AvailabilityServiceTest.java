package com.chirag.pharmacyservice.service;

import com.chirag.pharmacyservice.dto.response.AvailabilityResponse;
import com.chirag.pharmacyservice.entity.Pharmacy;
import com.chirag.pharmacyservice.entity.PharmacyStock;
import com.chirag.pharmacyservice.entity.PharmacyStock.StockStatus;
import com.chirag.pharmacyservice.exception.BusinessRuleViolationException;
import com.chirag.pharmacyservice.repository.PharmacyHoursRepository;
import com.chirag.pharmacyservice.repository.PharmacyRepository;
import com.chirag.pharmacyservice.repository.PharmacyStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AvailabilityServiceTest {

    private static final String KEY = "paracetamol:650mg:tablet";
    private static final UUID BANDRA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID DADAR = UUID.fromString("10000000-0000-4000-8000-000000000003");
    private static final UUID DELHI = UUID.fromString("10000000-0000-4000-8000-000000000004");

    private PharmacyStockRepository stockRepository;
    private AvailabilityService service;

    @BeforeEach
    void setUp() {
        stockRepository = mock(PharmacyStockRepository.class);
        PharmacyHoursRepository hours = mock(PharmacyHoursRepository.class);
        when(hours.findByPharmacy_PharmacyIdIn(any())).thenReturn(List.of());
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
        PharmacyService pharmacyService = new PharmacyService(mock(PharmacyRepository.class), hours, clock);
        service = new AvailabilityService(stockRepository, pharmacyService);

        // Dadar is farther from the search point than Bandra; Delhi is far away.
        when(stockRepository.findAvailable(eq(KEY), any())).thenReturn(List.of(
                row(DADAR, "Shree Ganesh Medical Hall", "19.0178", "72.8420", StockStatus.LOW),
                row(DELHI, "Connaught Medical Hall", "28.6315", "77.2167", StockStatus.IN_STOCK),
                row(BANDRA, "Sai Krupa Chemists", "19.0620", "72.8340", StockStatus.IN_STOCK)));
    }

    private PharmacyStock row(UUID id, String name, String lat, String lon, StockStatus status) {
        Pharmacy p = Pharmacy.builder().pharmacyId(id).name(name).city("City").state("State").pinCode("400001")
                .addressLine1("1 Main Road").latitude(new BigDecimal(lat)).longitude(new BigDecimal(lon))
                .timeZone("Asia/Kolkata").open24Hours(true).active(true).build();
        return PharmacyStock.builder().pharmacy(p).drugKey(KEY).stockStatus(status).version(0L)
                .updatedAt(LocalDateTime.of(2026, 11, 26, 18, 0)).build();
    }

    @Test
    void listsNearestFirst_withDistanceAndLastConfirmed_andLeavesOutFarOnes() {
        List<AvailabilityResponse> r = service.search(KEY, 19.0596, 72.8295, 10);

        assertThat(r).extracting(a -> a.pharmacy().pharmacyId()).containsExactly(BANDRA, DADAR);
        assertThat(r.get(0).pharmacy().distanceKm()).isLessThan(r.get(1).pharmacy().distanceKm());
        assertThat(r.get(0).stockStatus()).isEqualTo(StockStatus.IN_STOCK);
        assertThat(r.get(1).stockStatus()).isEqualTo(StockStatus.LOW);
        assertThat(r.get(0).lastConfirmed()).isEqualTo(LocalDateTime.of(2026, 11, 26, 18, 0));
    }

    @Test
    void aWiderRadiusBringsInFartherPharmacies_butNeverBeyondFiftyKm() {
        assertThat(service.search(KEY, 19.0596, 72.8295, 50)).hasSize(2);
        assertThatThrownBy(() -> service.search(KEY, 19.0596, 72.8295, 51)).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void theDrugKeyIsTrimmedAndLowerCased() {
        assertThat(service.search("  Paracetamol:650MG:Tablet ", 19.0596, 72.8295, 10)).hasSize(2);
    }

    @Test
    void asksOnlyForInStockAndLow() {
        service.search(KEY, 19.0596, 72.8295, 10);
        org.mockito.ArgumentCaptor<Collection<StockStatus>> captor = org.mockito.ArgumentCaptor.forClass(Collection.class);
        org.mockito.Mockito.verify(stockRepository).findAvailable(eq(KEY), captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(StockStatus.IN_STOCK, StockStatus.LOW);
    }

    @Test
    void nothingFound_isAnEmptyList() {
        assertThat(service.search("unknown:1mg:tablet", 19.0596, 72.8295, 10)).isEmpty();
    }

    @Test
    void aMissingDrugKey_orAPointNotOnEarth_isRefused() {
        assertThatThrownBy(() -> service.search(" ", 19, 72, 10)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.search(KEY, 95, 72, 10)).isInstanceOf(BusinessRuleViolationException.class);
    }
}
