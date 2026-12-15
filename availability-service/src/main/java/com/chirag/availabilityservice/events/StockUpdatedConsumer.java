package com.chirag.availabilityservice.events;

import com.chirag.availabilityservice.index.IndexUpdater;
import com.chirag.common.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Reads pharmacy.stock-updated. The rules are in IndexUpdater, which the index rebuild uses too.
//
//   Redis down: IndexUnavailableException goes up, the error handler waits and tries again (app.events.retries), then the DLT.
//   Broken event: NonRetryableEventException goes straight to the dead-letter topic.
//   Old or repeated event: ignored (its version is not newer).
@Component
public class StockUpdatedConsumer {

    private final IndexUpdater updater;

    public StockUpdatedConsumer(IndexUpdater updater) {
        this.updater = updater;
    }

    @KafkaListener(topics = Topics.STOCK_UPDATED, groupId = "availability-service")
    public void onMessage(String json) {
        updater.applyStockJson(json);
    }
}
