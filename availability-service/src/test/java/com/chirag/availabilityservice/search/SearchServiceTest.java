package com.chirag.availabilityservice.search;

import com.chirag.availabilityservice.exception.BusinessRuleViolationException;
import com.chirag.availabilityservice.exception.IndexUnavailableException;
import com.chirag.availabilityservice.index.IndexUpdater;
import com.chirag.availabilityservice.index.InMemorySearchIndex;
import com.chirag.common.events.PharmacyUpdatedEvent;
import com.chirag.common.events.StockUpdatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchServiceTest {

    private static final UUID NEAR = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID FAR = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID LONDON = UUID.fromString("10000000-0000-4000-8000-000000000003");
    private static final String DRUG = "paracetamol:650mg:tablet";
    // Friday 2026-12-04, 10:30 in India (05:00 UTC).
    private static final Instant NOW = Instant.parse("2026-12-04T05:00:00Z");
    // Bandra, Mumbai.
    private static final double LAT = 19.0596;
    private static final double LON = 72.8295;

    private InMemorySearchIndex index;
    private IndexUpdater updater;
    private SearchService service;

    @BeforeEach
    void setUp() {
        index = new InMemorySearchIndex();
        index.markReady();
        updater = new IndexUpdater(index, new com.chirag.common.events.EventCodec());
        service = new SearchService(index, Clock.fixed(NOW, ZoneId.of("UTC")), 1440);
    }

    private void pharmacy(UUID id, String name, double lat, double lon, String zone, boolean h24, boolean active, List<PharmacyUpdatedEvent.Hours> hours) {
        updater.applyPharmacy(1, new PharmacyUpdatedEvent(id, name, "1 Road", "Area", "City", "State", "400001", "022-1111",
                lat, lon, zone, h24, active, hours));
    }

    private void stock(UUID id, String status, String at) {
        updater.applyStock(1, new StockUpdatedEvent(id, DRUG, status, at));
    }

    private static List<PharmacyUpdatedEvent.Hours> fridayNineToNine() {
        return List.of(new PharmacyUpdatedEvent.Hours("FRIDAY", "09:00", "21:00"));
    }

    @Test
    void nearestFirst_withDistance_hoursAndWhenItWasConfirmed() {
        pharmacy(FAR, "Far Chemist", 19.1176, 72.9060, "Asia/Kolkata", false, true, fridayNineToNine());      // Powai, about 10 km
        pharmacy(NEAR, "Near Chemist", 19.0544, 72.8402, "Asia/Kolkata", false, true, fridayNineToNine());    // Bandra, about 1 km
        stock(FAR, "LOW", "2026-12-04T04:00:00Z");
        stock(NEAR, "IN_STOCK", "2026-12-04T04:30:00Z");

        SearchResponse response = service.search(DRUG, LAT, LON, 25);

        assertThat(response.indexStatus()).isEqualTo("READY");
        assertThat(response.count()).isEqualTo(2);
        assertThat(response.results()).extracting(SearchResponse.Result::name).containsExactly("Near Chemist", "Far Chemist");
        SearchResponse.Result first = response.results().get(0);
        assertThat(first.availability()).isEqualTo("IN_STOCK");
        assertThat(first.distanceKm()).isBetween(0.5, 2.0);
        assertThat(first.openNow()).isTrue();
        assertThat(first.todayHours()).isEqualTo("09:00 - 21:00");
        assertThat(first.lastConfirmed()).isEqualTo("2026-12-04T04:30:00Z");
        assertThat(response.results().get(1).availability()).isEqualTo("LOW");
    }

    @Test
    void aPharmacyThatSaysOut_orSaidNothing_isNotListed() {
        pharmacy(NEAR, "Near Chemist", 19.0544, 72.8402, "Asia/Kolkata", false, true, fridayNineToNine());
        pharmacy(FAR, "Silent Chemist", 19.0600, 72.8300, "Asia/Kolkata", false, true, fridayNineToNine());
        stock(NEAR, "OUT", "2026-12-04T04:30:00Z");

        assertThat(service.search(DRUG, LAT, LON, 25).results()).isEmpty();
    }

    @Test
    void anOldStatus_isShownAsUnconfirmed() {
        pharmacy(NEAR, "Near Chemist", 19.0544, 72.8402, "Asia/Kolkata", false, true, fridayNineToNine());
        // 25 hours before NOW, the limit is 24 hours.
        stock(NEAR, "IN_STOCK", "2026-12-03T04:00:00Z");

        SearchResponse.Result result = service.search(DRUG, LAT, LON, 25).results().get(0);

        assertThat(result.availability()).isEqualTo("UNCONFIRMED");
        assertThat(result.lastConfirmed()).isEqualTo("2026-12-03T04:00:00Z");
    }

    @Test
    void theFreshnessLimitIsASetting() {
        pharmacy(NEAR, "Near Chemist", 19.0544, 72.8402, "Asia/Kolkata", false, true, fridayNineToNine());
        stock(NEAR, "IN_STOCK", "2026-12-04T04:30:00Z");   // 30 minutes old
        SearchService strict = new SearchService(index, Clock.fixed(NOW, ZoneId.of("UTC")), 1);   // 1 minute

        assertThat(strict.search(DRUG, LAT, LON, 25).results().get(0).availability()).isEqualTo("UNCONFIRMED");
    }

    @Test
    void openNowIsWorkedOutInThePharmacysOwnTimeZone() {
        // 05:00 UTC is 10:30 in India but 05:00 in London. The same hours (09:00 to 21:00) mean open in one, closed in the other.
        pharmacy(NEAR, "Indian Chemist", 19.0544, 72.8402, "Asia/Kolkata", false, true, fridayNineToNine());
        pharmacy(LONDON, "London Chemist", 19.0600, 72.8300, "Europe/London", false, true, fridayNineToNine());
        stock(NEAR, "IN_STOCK", "2026-12-04T04:30:00Z");
        stock(LONDON, "IN_STOCK", "2026-12-04T04:30:00Z");

        SearchResponse response = service.search(DRUG, LAT, LON, 25);

        assertThat(response.results()).extracting(SearchResponse.Result::name, SearchResponse.Result::openNow)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("Indian Chemist", true),
                        org.assertj.core.groups.Tuple.tuple("London Chemist", false));
    }

    @Test
    void whileTheIndexIsRebuilding_theAnswerSaysSo() {
        index.wipe();

        SearchResponse response = service.search(DRUG, LAT, LON, 5);

        assertThat(response.indexStatus()).isEqualTo("REBUILDING");
        assertThat(response.results()).isEmpty();
    }

    @Test
    void theDrugKeyMayBeTypedInAnyLetterCase() {
        pharmacy(NEAR, "Near Chemist", 19.0544, 72.8402, "Asia/Kolkata", false, true, fridayNineToNine());
        stock(NEAR, "IN_STOCK", "2026-12-04T04:30:00Z");

        assertThat(service.search("  Paracetamol:650MG:Tablet", LAT, LON, 5).results()).hasSize(1);
    }

    @Test
    void theRadiusLimitsTheAnswer() {
        pharmacy(FAR, "Far Chemist", 19.1176, 72.9060, "Asia/Kolkata", false, true, fridayNineToNine());   // about 10 km
        stock(FAR, "IN_STOCK", "2026-12-04T04:30:00Z");

        assertThat(service.search(DRUG, LAT, LON, 5).results()).isEmpty();
        assertThat(service.search(DRUG, LAT, LON, 12).results()).hasSize(1);
    }

    @Test
    void atMostTwentyAreReturned() {
        for (int i = 0; i < 25; i++) {
            UUID id = UUID.nameUUIDFromBytes(("p" + i).getBytes());
            pharmacy(id, "Chemist " + i, 19.0596 + i * 0.001, 72.8295, "Asia/Kolkata", true, true, List.of());
            stock(id, "IN_STOCK", "2026-12-04T04:30:00Z");
        }

        SearchResponse response = service.search(DRUG, LAT, LON, 25);

        assertThat(response.count()).isEqualTo(20);
        assertThat(response.results().get(0).name()).isEqualTo("Chemist 0");
    }

    @Test
    void aTwentyFourHourPharmacy_isOpenWithNoHoursRows() {
        pharmacy(NEAR, "All Night Chemist", 19.0544, 72.8402, "Asia/Kolkata", true, true, List.of());
        stock(NEAR, "IN_STOCK", "2026-12-04T04:30:00Z");

        SearchResponse.Result result = service.search(DRUG, LAT, LON, 5).results().get(0);

        assertThat(result.openNow()).isTrue();
        assertThat(result.todayHours()).isEqualTo("Open 24 hours");
    }

    @Test
    void anInactivePharmacy_isNotListed() {
        pharmacy(NEAR, "Near Chemist", 19.0544, 72.8402, "Asia/Kolkata", false, true, fridayNineToNine());
        stock(NEAR, "IN_STOCK", "2026-12-04T04:30:00Z");
        updater.applyPharmacy(2, new PharmacyUpdatedEvent(NEAR, "Near Chemist", "1 Road", "Area", "City", "State", "400001", "022-1111",
                19.0544, 72.8402, "Asia/Kolkata", false, false, fridayNineToNine()));

        assertThat(service.search(DRUG, LAT, LON, 5).results()).isEmpty();
    }

    @Test
    void badInput_isRefused() {
        assertThatThrownBy(() -> service.search(" ", LAT, LON, 5)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.search(null, LAT, LON, 5)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.search(DRUG, 91, LON, 5)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.search(DRUG, LAT, 181, 5)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.search(DRUG, LAT, LON, 0)).isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> service.search(DRUG, LAT, LON, 26)).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void whenRedisIsDown_theErrorGoesUp_neverAnEmptyList() {
        index.down(true);

        assertThatThrownBy(() -> service.search(DRUG, LAT, LON, 5)).isInstanceOf(IndexUnavailableException.class);
    }
}
