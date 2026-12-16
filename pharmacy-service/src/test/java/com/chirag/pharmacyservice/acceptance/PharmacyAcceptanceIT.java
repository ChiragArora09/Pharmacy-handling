package com.chirag.pharmacyservice.acceptance;

import com.chirag.common.events.Topics;
import com.chirag.common.security.CurrentUser;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.pharmacyservice.client.Eligibility;
import com.chirag.pharmacyservice.client.PrescriptionClient;
import com.chirag.pharmacyservice.entity.OutboxEvent;
import com.chirag.pharmacyservice.outbox.OutboxRelay;
import com.chirag.pharmacyservice.outbox.OutboxWriter;
import com.chirag.pharmacyservice.repository.OutboxEventRepository;
import com.chirag.pharmacyservice.service.FillService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Acceptance checks that need the real thing: a real MySQL (unique index, transactions) and a real Kafka.
// Both start in Docker for this test and are thrown away afterwards. No Docker on the machine: the test is skipped.
//
//   1  100 patients' taps at the same moment on one prescription: exactly one open fill and one event.
//   2  The outbox: a rolled-back change leaves no event; a saved event waits when Kafka is down and is delivered afterwards.
//   6  Another patient, or another pharmacy, cannot see or change a fill (403), and no login at all is 401.
//
// The prescription service is faked here (it has its own database); everything else is the real application.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.security.jwt.secret=" + PharmacyAcceptanceIT.SECRET,
        // The scheduled relay waits an hour, so the test decides when events are published.
        "app.outbox.relay-interval-ms=3600000"
})
@AutoConfigureMockMvc
class PharmacyAcceptanceIT {

    static final String SECRET = "acceptance-test-secret-0123456789-abcdefghij";

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PRIYA = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID NAMMA = UUID.fromString("10000000-0000-4000-8000-000000000007");

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("pharmacy_db");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306)
                + "/pharmacy_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @MockBean
    PrescriptionClient prescriptionClient;

    @Autowired
    FillService fillService;
    @Autowired
    OutboxWriter outboxWriter;
    @Autowired
    OutboxRelay relay;
    @Autowired
    OutboxEventRepository outboxRepository;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionTemplate transactions;
    @Autowired
    JwtIssuer jwtIssuer;
    @Autowired
    MockMvc mvc;

    private static CurrentUser patient(UUID patientId) {
        return new CurrentUser(UUID.randomUUID(), Role.PATIENT, patientId, null);
    }

    private void prescriptionIsEligible(UUID prescriptionId, UUID patientId, UUID pharmacyId) {
        when(prescriptionClient.checkEligibility(prescriptionId)).thenReturn(new Eligibility(
                prescriptionId, true, "ELIGIBLE", "ok", "REFILL", patientId, pharmacyId,
                new Eligibility.MedicationInfo("Dolo 650", "paracetamol", "650 mg", "tablet")));
    }

    private int openFills(UUID prescriptionId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM fill_records WHERE prescription_id = ? AND fill_status IN ('PENDING','READY_FOR_PICKUP')",
                Integer.class, prescriptionId.toString());
        return count == null ? 0 : count;
    }

    private int eventsMentioning(UUID prescriptionId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE payload LIKE ?",
                Integer.class, "%" + prescriptionId + "%");
        return count == null ? 0 : count;
    }

    // ------------------------------------------------------------------ 1: the double tap, 100 times over

    @Test
    void acceptance1_hundredTapsAtTheSameMomentMakeOneOpenFillAndOneEvent() throws Exception {
        UUID rx = UUID.randomUUID();
        prescriptionIsEligible(rx, ROHAN, SAI_KRUPA);

        int taps = 100;
        ExecutorService pool = Executors.newFixedThreadPool(taps);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        List<Future<?>> running = new ArrayList<>();
        for (int i = 0; i < taps; i++) {
            String key = "tap-" + i;
            running.add(pool.submit(() -> {
                go.await();
                try {
                    // Each tap has its own key, so only the "one open fill" rule can stop the others.
                    FillService.RefillResult result = fillService.requestRefill(patient(ROHAN), rx, key);
                    if (result.created()) {
                        created.incrementAndGet();
                    }
                } catch (Exception e) {
                    refused.incrementAndGet();
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : running) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(created.get()).as("taps that created a fill").isEqualTo(1);
        assertThat(refused.get()).as("taps that were refused").isEqualTo(taps - 1);
        assertThat(openFills(rx)).as("open fills in MySQL").isEqualTo(1);
        assertThat(eventsMentioning(rx)).as("events in the outbox").isEqualTo(1);
    }

    // ------------------------------------------------------------------ 2: the outbox

    @Test
    void acceptance2_aRolledBackChangeLeavesNoEvent() {
        UUID marker = UUID.randomUUID();

        assertThatThrownBy(() -> transactions.executeWithoutResult(tx -> {
            outboxWriter.add(Topics.FILL_STATUS_CHANGED, "TEST", marker.toString(), 1, Map.of("marker", marker.toString()));
            throw new IllegalStateException("the change failed after the event was written");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(eventsMentioning(marker)).isZero();
    }

    @Test
    void acceptance2_aSavedEventWaitsWhileKafkaIsDownAndIsDeliveredAfterwards() {
        UUID marker = UUID.randomUUID();
        transactions.executeWithoutResult(tx ->
                outboxWriter.add(Topics.FILL_STATUS_CHANGED, "TEST", marker.toString(), 1, Map.of("marker", marker.toString())));
        assertThat(eventsMentioning(marker)).isEqualTo(1);

        // A relay whose Kafka address leads nowhere: the send fails, the row must stay unsent.
        Map<String, Object> broken = new HashMap<>();
        broken.put("bootstrap.servers", "localhost:1");
        broken.put("key.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        broken.put("value.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        broken.put("max.block.ms", "500");
        broken.put("delivery.timeout.ms", "1000");
        broken.put("request.timeout.ms", "500");
        KafkaTemplate<String, String> kafkaThatIsDown = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(broken));
        OutboxRelay relayWithoutKafka = new OutboxRelay(outboxRepository, kafkaThatIsDown, Clock.systemUTC(), 1000);

        assertThat(relayWithoutKafka.publishPending()).isZero();
        assertThat(sentAt(marker)).as("sent_at while Kafka is down").isNull();

        // The real relay, with the real Kafka: the same row goes out and is marked sent.
        assertThat(relay.publishPending()).isGreaterThanOrEqualTo(1);
        assertThat(sentAt(marker)).as("sent_at after Kafka is back").isNotNull();
        assertThat(readFromKafka(Topics.FILL_STATUS_CHANGED, marker.toString()))
                .as("the message read back from Kafka").contains(marker.toString());
    }

    private Object sentAt(UUID marker) {
        return jdbc.queryForObject("SELECT sent_at FROM outbox_events WHERE payload LIKE ?", Object.class, "%" + marker + "%");
    }

    // Reads the topic from the start with a plain consumer until a message with this key shows up.
    private String readFromKafka(String topic, String key) {
        Map<String, Object> config = new HashMap<>();
        config.put("bootstrap.servers", KAFKA.getBootstrapServers());
        config.put("group.id", "acceptance-" + UUID.randomUUID());
        config.put("auto.offset.reset", "earliest");
        config.put("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        config.put("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
            consumer.subscribe(List.of(topic));
            long deadline = System.currentTimeMillis() + 30_000;
            while (System.currentTimeMillis() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key())) {
                        return record.value();
                    }
                }
            }
        }
        return "";
    }

    // ------------------------------------------------------------------ 6: whose data

    @Test
    void acceptance6_anotherPatientOrPharmacyGetsForbiddenAndNoLoginGetsUnauthorized() throws Exception {
        UUID rx = UUID.randomUUID();
        prescriptionIsEligible(rx, ROHAN, SAI_KRUPA);
        UUID fillId = fillService.requestRefill(patient(ROHAN), rx, "owner-" + UUID.randomUUID()).fill().fillRecordId();

        String rohan = bearer(Role.PATIENT, ROHAN, null);
        String priya = bearer(Role.PATIENT, PRIYA, null);
        String owner = bearer(Role.PHARMACY, null, SAI_KRUPA);
        String otherPharmacy = bearer(Role.PHARMACY, null, NAMMA);

        mvc.perform(get("/api/v1/fills/" + fillId).header("Authorization", rohan)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/fills/" + fillId).header("Authorization", owner)).andExpect(status().isOk());

        mvc.perform(get("/api/v1/fills/" + fillId).header("Authorization", priya)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/fills/" + fillId + "/history").header("Authorization", priya)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/fills/" + fillId).header("Authorization", otherPharmacy)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/fills/" + fillId + "/status").header("Authorization", otherPharmacy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toStatus\":\"READY_FOR_PICKUP\",\"expectedVersion\":0}"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/fills/" + fillId)).andExpect(status().isUnauthorized());
    }

    private String bearer(Role role, UUID patientId, UUID pharmacyId) {
        return "Bearer " + jwtIssuer.issue(UUID.randomUUID(), role, patientId, pharmacyId, Duration.ofMinutes(5)).value();
    }
}
