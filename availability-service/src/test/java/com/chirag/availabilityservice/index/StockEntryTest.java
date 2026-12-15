package com.chirag.availabilityservice.index;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockEntryTest {

    @Test
    void survivesBeingWrittenAsTextAndReadBack() {
        StockEntry entry = new StockEntry("LOW", Instant.parse("2026-12-04T05:00:00Z"), 7);

        assertThat(entry.toText()).isEqualTo("LOW|2026-12-04T05:00:00Z|7");
        assertThat(StockEntry.parse(entry.toText())).isEqualTo(entry);
    }

    @Test
    void onlyInStockAndLowCountAsHavingTheDrug() {
        assertThat(new StockEntry("IN_STOCK", Instant.EPOCH, 1).hasStock()).isTrue();
        assertThat(new StockEntry("LOW", Instant.EPOCH, 1).hasStock()).isTrue();
        assertThat(new StockEntry("OUT", Instant.EPOCH, 1).hasStock()).isFalse();
    }

    @Test
    void textThatIsNotAnEntry_isRefused() {
        assertThatThrownBy(() -> StockEntry.parse("LOW|2026-12-04T05:00:00Z")).isInstanceOf(IllegalArgumentException.class);
    }
}
