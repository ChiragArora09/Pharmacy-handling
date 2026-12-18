package com.health.availabilityservice.events;

import com.health.availabilityservice.index.IndexUpdater;
import com.health.common.events.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Reads pharmacy.updated. Same handling of failures as StockUpdatedConsumer.
@Component
public class PharmacyUpdatedConsumer {

    private final IndexUpdater updater;

    public PharmacyUpdatedConsumer(IndexUpdater updater) {
        this.updater = updater;
    }

    @KafkaListener(topics = Topics.PHARMACY_UPDATED, groupId = "availability-service")
    public void onMessage(String json) {
        updater.applyPharmacyJson(json);
    }
}
