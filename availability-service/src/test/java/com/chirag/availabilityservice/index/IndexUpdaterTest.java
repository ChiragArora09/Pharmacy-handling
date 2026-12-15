package com.chirag.availabilityservice.index;

import com.chirag.availabilityservice.index.IndexUpdater.Outcome;
import com.chirag.common.events.EventCodec;
import com.chirag.common.events.EventEnvelope;
import com.chirag.common.events.EventTypes;
import com.chirag.common.events.NonRetryableEventException;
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

class IndexUpdaterTest {

    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String DRUG = "paracetamol:650mg:tablet";
    private static final String AT = "2026-12-04T05:00:00Z";

    private InMemorySearchIndex index;
    private IndexUpdater updater;
    private final EventCodec codec = new EventCodec();
    private final Clock clock = Clock.fixed(Instant.parse(AT), ZoneId.of("Asia/Kolkata"));

    @BeforeEach
    void setUp() {
        index = new InMemorySearchIndex();
        updater = new IndexUpdater(index, codec);
    }

    private static PharmacyUpdatedEvent pharmacy(boolean active, double lat, double lon) {
        return new PharmacyUpdatedEvent(SAI_KRUPA, "Sai Krupa Medicals", "12 Linking Road", "Bandra West", "Mumbai", "Maharashtra",
                "400050", "022-26401234", lat, lon, "Asia/Kolkata", false, active,
                List.of(new PharmacyUpdatedEvent.Hours("FRIDAY", "09:00", "21:00")));
    }

    private static StockUpdatedEvent stock(String status) {
        return new StockUpdatedEvent(SAI_KRUPA, DRUG, status, AT);
    }

    // ------------------------------------------------------------------ order of arrival

    @Test
    void stockFirst_thenThePharmacy_addsTheGeoEntryWhenTheDetailsArrive() {
        updater.applyStock(1, stock("IN_STOCK"));
        assertThat(index.inGeo(DRUG, SAI_KRUPA)).as("no position known yet").isFalse();
        assertThat(index.stockEntry(SAI_KRUPA, DRUG)).isPresent();

        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
    }

    @Test
    void pharmacyFirst_thenStock_addsTheGeoEntryWhenTheStockArrives() {
        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));
        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isFalse();

        updater.applyStock(1, stock("LOW"));

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
    }

    // ------------------------------------------------------------------ status changes

    @Test
    void out_removesThePharmacyFromTheDrugsGeoIndex_butKeepsTheStatus() {
        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));
        updater.applyStock(1, stock("IN_STOCK"));

        updater.applyStock(2, stock("OUT"));

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isFalse();
        assertThat(index.stockEntry(SAI_KRUPA, DRUG).orElseThrow().status()).isEqualTo("OUT");
    }

    @Test
    void backInStock_addsItAgain() {
        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));
        updater.applyStock(1, stock("OUT"));
        updater.applyStock(2, stock("IN_STOCK"));

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
    }

    // ------------------------------------------------------------------ versions

    @Test
    void anOlderStockEvent_isIgnored_soAnOldInStockCannotUndoOut() {
        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));
        updater.applyStock(5, stock("OUT"));

        Outcome outcome = updater.applyStock(4, stock("IN_STOCK"));

        assertThat(outcome).isEqualTo(Outcome.STALE);
        assertThat(index.stockEntry(SAI_KRUPA, DRUG).orElseThrow().status()).isEqualTo("OUT");
        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isFalse();
    }

    @Test
    void theSameVersionAgain_isIgnored_aNewerOneIsApplied() {
        updater.applyStock(3, stock("LOW"));

        assertThat(updater.applyStock(3, stock("IN_STOCK"))).isEqualTo(Outcome.STALE);
        assertThat(index.stockEntry(SAI_KRUPA, DRUG).orElseThrow().status()).isEqualTo("LOW");
        assertThat(updater.applyStock(4, stock("IN_STOCK"))).isEqualTo(Outcome.APPLIED);
        assertThat(index.stockEntry(SAI_KRUPA, DRUG).orElseThrow().status()).isEqualTo("IN_STOCK");
    }

    @Test
    void anOlderPharmacyEvent_isIgnored() {
        updater.applyPharmacy(200, pharmacy(true, 19.0596, 72.8295));

        assertThat(updater.applyPharmacy(100, pharmacy(false, 0, 0))).isEqualTo(Outcome.STALE);
        assertThat(index.pharmacy(SAI_KRUPA).orElseThrow().active()).isTrue();
    }

    @Test
    void theDrugKeyIsMatchedWhateverTheLetterCase() {
        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));
        updater.applyStock(1, new StockUpdatedEvent(SAI_KRUPA, "  Paracetamol:650MG:Tablet ", "IN_STOCK", AT));

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
    }

    // ------------------------------------------------------------------ pharmacy changes

    @Test
    void anInactivePharmacy_disappearsFromEveryDrugsIndex() {
        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));
        updater.applyStock(1, stock("IN_STOCK"));
        updater.applyStock(1, new StockUpdatedEvent(SAI_KRUPA, "metformin:500mg:tablet", "LOW", AT));

        updater.applyPharmacy(200, pharmacy(false, 19.0596, 72.8295));

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isFalse();
        assertThat(index.inGeo("metformin:500mg:tablet", SAI_KRUPA)).isFalse();
    }

    @Test
    void aStockEventForAnInactivePharmacy_addsNothingToTheGeoIndex() {
        updater.applyPharmacy(100, pharmacy(false, 19.0596, 72.8295));
        updater.applyStock(1, stock("IN_STOCK"));

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isFalse();
    }

    @Test
    void aPharmacyThatMoved_isMovedInTheIndex() {
        updater.applyPharmacy(100, pharmacy(true, 19.0596, 72.8295));
        updater.applyStock(1, stock("IN_STOCK"));

        updater.applyPharmacy(200, pharmacy(true, 28.6139, 77.2090));

        assertThat(index.geoSearch(DRUG, 77.2090, 28.6139, 1, 20)).hasSize(1);
        assertThat(index.geoSearch(DRUG, 72.8295, 19.0596, 1, 20)).isEmpty();
    }

    // ------------------------------------------------------------------ JSON in, broken events out

    @Test
    void jsonEvents_areDecodedAndApplied() {
        String pharmacyJson = codec.toJson(EventEnvelope.of(EventTypes.PHARMACY_UPDATED, 100, pharmacy(true, 19.0596, 72.8295), clock));
        String stockJson = codec.toJson(EventEnvelope.of(EventTypes.STOCK_UPDATED, 1, stock("IN_STOCK"), clock));

        assertThat(updater.applyPharmacyJson(pharmacyJson)).isEqualTo(Outcome.APPLIED);
        assertThat(updater.applyStockJson(stockJson)).isEqualTo(Outcome.APPLIED);
        assertThat(updater.applyStockJson(stockJson)).as("the same event twice").isEqualTo(Outcome.STALE);

        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
    }

    @Test
    void brokenEvents_areNotRetryable() {
        assertThatThrownBy(() -> updater.applyStockJson("not json")).isInstanceOf(NonRetryableEventException.class);
        assertThatThrownBy(() -> updater.applyStock(1, stock("PLENTY"))).isInstanceOf(NonRetryableEventException.class);
        assertThatThrownBy(() -> updater.applyStock(1, new StockUpdatedEvent(SAI_KRUPA, "  ", "LOW", AT)))
                .isInstanceOf(NonRetryableEventException.class);
        assertThatThrownBy(() -> updater.applyStock(1, new StockUpdatedEvent(SAI_KRUPA, DRUG, "LOW", "yesterday")))
                .isInstanceOf(NonRetryableEventException.class);
        assertThatThrownBy(() -> updater.applyPharmacy(1, pharmacy(true, 95, 72.8)))
                .isInstanceOf(NonRetryableEventException.class);
        assertThatThrownBy(() -> updater.applyPharmacy(1, pharmacy(true, 19.0, 200)))
                .isInstanceOf(NonRetryableEventException.class);
    }

    @Test
    void whenRedisIsDown_theErrorGoesUp_soTheConsumerRetries() {
        index.down(true);

        assertThatThrownBy(() -> updater.applyStock(1, stock("LOW")))
                .isInstanceOf(com.chirag.availabilityservice.exception.IndexUnavailableException.class);
    }
}
