package com.chirag.availabilityservice.acceptance;

import com.chirag.availabilityservice.index.IndexRebuilder;
import com.chirag.availabilityservice.index.IndexUpdater;
import com.chirag.availabilityservice.index.IndexUpdater.Outcome;
import com.chirag.availabilityservice.index.KafkaTopicReplayer;
import com.chirag.availabilityservice.index.RedisSearchIndex;
import com.chirag.availabilityservice.search.SearchResponse;
import com.chirag.availabilityservice.search.SearchService;
import com.chirag.common.events.EventCodec;
import com.chirag.common.events.EventEnvelope;
import com.chirag.common.events.PharmacyUpdatedEvent;
import com.chirag.common.events.StockUpdatedEvent;
import com.chirag.common.events.Topics;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// Acceptance 4 and 5 with a real Redis and a real Kafka in Docker (no Spring application needed: the classes are
// plain objects). Without Docker the test is skipped.
//
//   4  An older stock event arriving late does not overwrite a newer one.
//   5  Redis is wiped: searches say REBUILDING instead of "nobody has it", then the index is rebuilt from Kafka.
@Testcontainers(disabledWithoutDocker = true)
class RedisKafkaIT {

    private static final double BANDRA_LAT = 19.0596;
    private static final double BANDRA_LON = 72.8295;

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.4")).withExposedPorts(6379);

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    private static final EventCodec CODEC = new EventCodec();

    private static StringRedisTemplate redis;
    private static RedisSearchIndex index;
    private static IndexUpdater updater;
    private static SearchService search;

    @BeforeAll
    static void connect() {
        LettuceConnectionFactory factory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        index = new RedisSearchIndex(redis);
        updater = new IndexUpdater(index, CODEC);
        search = new SearchService(index, Clock.systemUTC(), 1440);
    }

    @BeforeEach
    void emptyRedis() throws Exception {
        REDIS.execInContainer("redis-cli", "FLUSHALL");
    }

    private static PharmacyUpdatedEvent pharmacy(UUID id) {
        return new PharmacyUpdatedEvent(id, "Sai Krupa Medicals", "12 Linking Road", "Bandra West", "Mumbai", "Maharashtra",
                "400050", "022-26401234", BANDRA_LAT, BANDRA_LON, "Asia/Kolkata", true, true, List.of());
    }

    private static StockUpdatedEvent stock(UUID id, String drug, String status) {
        return new StockUpdatedEvent(id, drug, status, Instant.now().toString());
    }

    private SearchResponse find(String drug) {
        return search.search(drug, BANDRA_LAT, BANDRA_LON, 5);
    }

    // ------------------------------------------------------------------ 4

    @Test
    void acceptance4_aLateOlderStockEventDoesNotOverwriteANewerOne() {
        UUID pharmacyId = UUID.randomUUID();
        String drug = "paracetamol-650-tablet";
        assertThat(updater.applyPharmacy(1000, pharmacy(pharmacyId))).isEqualTo(Outcome.APPLIED);

        assertThat(updater.applyStock(5, stock(pharmacyId, drug, "IN_STOCK"))).isEqualTo(Outcome.APPLIED);
        assertThat(find(drug).count()).isEqualTo(1);

        // Version 3 happened before version 5 but arrived after it.
        assertThat(updater.applyStock(3, stock(pharmacyId, drug, "OUT"))).isEqualTo(Outcome.STALE);
        SearchResponse afterLateEvent = find(drug);
        assertThat(afterLateEvent.count()).as("pharmacies still shown").isEqualTo(1);
        assertThat(afterLateEvent.results().get(0).availability()).isEqualTo("IN_STOCK");

        // A genuinely newer event still wins.
        assertThat(updater.applyStock(6, stock(pharmacyId, drug, "OUT"))).isEqualTo(Outcome.APPLIED);
        assertThat(find(drug).count()).isZero();
    }

    // ------------------------------------------------------------------ 5

    @Test
    void acceptance5_wipedRedisIsRebuiltFromKafka() throws Exception {
        UUID pharmacyId = UUID.randomUUID();
        String drug = "amoxicillin-500-capsule";
        publish(Topics.PHARMACY_UPDATED, pharmacyId.toString(), "pharmacy.updated", System.currentTimeMillis(), pharmacy(pharmacyId));
        publish(Topics.STOCK_UPDATED, pharmacyId + "|" + drug, "pharmacy.stock-updated", 7, stock(pharmacyId, drug, "LOW"));

        IndexRebuilder rebuilder = new IndexRebuilder(index, new KafkaTopicReplayer(KAFKA.getBootstrapServers(), 30), updater);

        // Empty Redis: the first check builds the index.
        rebuilder.checkIndex();
        SearchResponse built = find(drug);
        assertThat(built.indexStatus()).isEqualTo("READY");
        assertThat(built.count()).isEqualTo(1);
        assertThat(built.results().get(0).availability()).isEqualTo("LOW");

        // Redis loses everything (a restart without saved data).
        REDIS.execInContainer("redis-cli", "FLUSHALL");
        SearchResponse whileEmpty = find(drug);
        assertThat(whileEmpty.indexStatus()).as("an empty index must not look like 'nobody has it'").isEqualTo("REBUILDING");
        assertThat(whileEmpty.count()).isZero();

        // The next scheduled check notices the missing marker and rebuilds from the topics.
        rebuilder.checkIndex();
        SearchResponse rebuilt = find(drug);
        assertThat(rebuilt.indexStatus()).isEqualTo("READY");
        assertThat(rebuilt.count()).isEqualTo(1);
        assertThat(rebuilt.results().get(0).pharmacyId()).isEqualTo(pharmacyId);
        assertThat(rebuilt.results().get(0).availability()).isEqualTo("LOW");
    }

    private static <T> void publish(String topic, String key, String type, long version, T payload) throws Exception {
        Map<String, Object> config = new HashMap<>();
        config.put("bootstrap.servers", KAFKA.getBootstrapServers());
        config.put("key.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        config.put("value.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        KafkaTemplate<String, String> kafka = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(config));
        EventEnvelope<T> event = EventEnvelope.of(type, version, payload, Clock.systemUTC());
        kafka.send(topic, key, CODEC.toJson(event)).get(15, TimeUnit.SECONDS);
    }
}
