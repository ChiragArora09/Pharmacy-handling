package com.chirag.availabilityservice.index;

import com.chirag.availabilityservice.exception.IndexUnavailableException;
import com.chirag.common.events.NonRetryableEventException;
import com.chirag.common.events.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

// Makes sure the index is complete. A marker key says "the index was built from Kafka". Every few seconds this checks the
// marker. No marker (a new Redis, or Redis was wiped) means the index is empty, so it is rebuilt: both compacted topics are
// read from the beginning and applied with the same rules as live events. Then the marker is set.
//
// While the marker is missing, searches answer indexStatus REBUILDING, so an empty list is never mistaken for "nobody has it".
// The live listeners keep running during a rebuild. An event applied twice is harmless because versions decide.
@Component
public class IndexRebuilder {

    private static final Logger log = LoggerFactory.getLogger(IndexRebuilder.class);

    private final SearchIndex index;
    private final TopicReplayer replayer;
    private final IndexUpdater updater;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public IndexRebuilder(SearchIndex index, TopicReplayer replayer, IndexUpdater updater) {
        this.index = index;
        this.replayer = replayer;
        this.updater = updater;
    }

    @Scheduled(fixedDelayString = "${app.availability.rebuild-check-ms:2000}")
    public void checkIndex() {
        try {
            if (index.isReady()) {
                return;
            }
        } catch (IndexUnavailableException e) {
            log.warn("Redis is not reachable, will check again: {}", e.getMessage());
            return;
        }
        rebuild();
    }

    // Returns true when the index is complete afterwards.
    public boolean rebuild() {
        if (!running.compareAndSet(false, true)) {
            return false;
        }
        try {
            log.info("The search index is empty. Rebuilding it from the Kafka topics.");
            // Pharmacies first, then stock. Either order gives the same result; this one adds each geo entry only once.
            replayer.replay(Topics.PHARMACY_UPDATED, skippingBadEvents(updater::applyPharmacyJson));
            replayer.replay(Topics.STOCK_UPDATED, skippingBadEvents(updater::applyStockJson));
            index.markReady();
            log.info("The search index is rebuilt and ready.");
            return true;
        } catch (RuntimeException e) {
            log.warn("The index rebuild stopped ({}). It will start again.", e.getMessage());
            return false;
        } finally {
            running.set(false);
        }
    }

    // A message that can never be applied is skipped, so one bad message cannot block the rebuild.
    private static Consumer<String> skippingBadEvents(Consumer<String> apply) {
        return json -> {
            try {
                apply.accept(json);
            } catch (NonRetryableEventException e) {
                log.warn("Skipped a message that cannot be applied: {}", e.getMessage());
            }
        };
    }
}
