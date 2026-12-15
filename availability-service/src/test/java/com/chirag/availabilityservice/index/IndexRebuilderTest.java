package com.chirag.availabilityservice.index;

import com.chirag.common.events.EventCodec;
import com.chirag.common.events.EventEnvelope;
import com.chirag.common.events.EventTypes;
import com.chirag.common.events.PharmacyUpdatedEvent;
import com.chirag.common.events.StockUpdatedEvent;
import com.chirag.common.events.Topics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class IndexRebuilderTest {

    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String DRUG = "paracetamol:650mg:tablet";
    private static final String AT = "2026-12-04T05:00:00Z";

    // The topics as a list of message texts, like a replay from the first message.
    private static class FakeReplayer implements TopicReplayer {
        final Map<String, List<String>> topics = new java.util.HashMap<>();
        final List<String> replayed = new ArrayList<>();
        boolean fail;

        @Override
        public void replay(String topic, Consumer<String> handler) {
            if (fail) {
                throw new IllegalStateException("Kafka is not reachable");
            }
            replayed.add(topic);
            topics.getOrDefault(topic, List.of()).forEach(handler);
        }
    }

    private final EventCodec codec = new EventCodec();
    private final Clock clock = Clock.fixed(Instant.parse(AT), ZoneId.of("Asia/Kolkata"));
    private InMemorySearchIndex index;
    private FakeReplayer replayer;
    private IndexRebuilder rebuilder;

    @BeforeEach
    void setUp() {
        index = new InMemorySearchIndex();
        replayer = new FakeReplayer();
        rebuilder = new IndexRebuilder(index, replayer, new IndexUpdater(index, codec));

        PharmacyUpdatedEvent pharmacy = new PharmacyUpdatedEvent(SAI_KRUPA, "Sai Krupa Medicals", "a", "b", "Mumbai", "Maharashtra",
                "400050", "022-1", 19.0596, 72.8295, "Asia/Kolkata", true, true, List.of());
        replayer.topics.put(Topics.PHARMACY_UPDATED, List.of(codec.toJson(EventEnvelope.of(EventTypes.PHARMACY_UPDATED, 100, pharmacy, clock))));
        replayer.topics.put(Topics.STOCK_UPDATED, List.of(codec.toJson(EventEnvelope.of(EventTypes.STOCK_UPDATED, 2,
                new StockUpdatedEvent(SAI_KRUPA, DRUG, "IN_STOCK", AT), clock))));
    }

    @Test
    void aWipedIndex_isRebuiltFromTheTwoTopics_andMarkedReady() {
        assertThat(index.isReady()).isFalse();

        rebuilder.checkIndex();

        assertThat(replayer.replayed).containsExactly(Topics.PHARMACY_UPDATED, Topics.STOCK_UPDATED);
        assertThat(index.isReady()).isTrue();
        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
        assertThat(index.pharmacy(SAI_KRUPA)).isPresent();
    }

    @Test
    void aCompleteIndex_isLeftAlone() {
        index.markReady();

        rebuilder.checkIndex();

        assertThat(replayer.replayed).isEmpty();
    }

    @Test
    void wipingRedisAgain_startsAnotherRebuild() {
        rebuilder.checkIndex();
        index.wipe();
        assertThat(index.isReady()).isFalse();

        rebuilder.checkIndex();

        assertThat(index.isReady()).isTrue();
        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
        assertThat(replayer.replayed).hasSize(4);
    }

    @Test
    void whenKafkaCannotBeRead_theIndexStaysNotReady_andTriesAgainNextTime() {
        replayer.fail = true;

        rebuilder.checkIndex();
        assertThat(index.isReady()).isFalse();

        replayer.fail = false;
        rebuilder.checkIndex();
        assertThat(index.isReady()).isTrue();
    }

    @Test
    void aMessageThatCannotBeApplied_isSkipped_andTheRestIsStillRebuilt() {
        replayer.topics.put(Topics.STOCK_UPDATED, List.of("this is not an event", replayer.topics.get(Topics.STOCK_UPDATED).get(0)));

        rebuilder.checkIndex();

        assertThat(index.isReady()).isTrue();
        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
    }

    @Test
    void whenRedisIsDown_nothingHappensAndNothingBreaks() {
        index.down(true);

        rebuilder.checkIndex();

        assertThat(replayer.replayed).isEmpty();
    }

    @Test
    void anEventThatWasAppliedLiveAndAgainByTheRebuild_changesNothing() {
        IndexUpdater live = new IndexUpdater(index, codec);
        live.applyStockJson(replayer.topics.get(Topics.STOCK_UPDATED).get(0));

        rebuilder.checkIndex();

        assertThat(index.stockEntry(SAI_KRUPA, DRUG).orElseThrow().version()).isEqualTo(2);
        assertThat(index.inGeo(DRUG, SAI_KRUPA)).isTrue();
    }
}
