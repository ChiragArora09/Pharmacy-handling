package com.health.prescriptionservice.acceptance;

import com.health.common.events.FillStatusChangedEvent;
import com.health.prescriptionservice.service.FillEventService;
import com.health.prescriptionservice.service.FillEventService.Outcome;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// Acceptance 3: Kafka delivers at least once, so the same "picked up" event can arrive twice (or at the same moment on
// two threads). The refill must be used once. Real MySQL in Docker; Kafka is not needed, the consumer is switched off
// and the event is handed to the same service the consumer calls.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.security.jwt.secret=" + ReplayedEventIT.SECRET,
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
class ReplayedEventIT {

    static final String SECRET = "acceptance-test-secret-0123456789-abcdefghij";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("prescription_db");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306)
                + "/prescription_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    FillEventService events;
    @Autowired
    JdbcTemplate jdbc;

    // A prescription that was filled 35 days ago and has 3 refills left, so a pickup must use exactly one.
    private UUID newPrescription() {
        UUID id = UUID.randomUUID();
        Long medicationId = jdbc.queryForObject("SELECT MIN(medication_id) FROM medications", Long.class);
        Long prescriberId = jdbc.queryForObject("SELECT MIN(prescriber_id) FROM prescribers", Long.class);
        LocalDate today = LocalDate.now();
        jdbc.update("INSERT INTO prescriptions (prescription_id, patient_id, pharmacy_id, medication_id, prescriber_id, rx_number, "
                        + "quantity_prescribed, days_supply, refills_authorized, refills_remaining, last_filled_date, "
                        + "next_refill_due_date, status, written_date, expiration_date) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 30, 30, 3, 3, ?, ?, 'ACTIVE', ?, ?)",
                id.toString(), UUID.randomUUID().toString(), UUID.randomUUID().toString(), medicationId, prescriberId,
                "IT-" + id.toString().substring(0, 8), today.minusDays(35), today.minusDays(5),
                today.minusDays(60), today.plusDays(300));
        return id;
    }

    private FillStatusChangedEvent pickedUp(UUID prescriptionId) {
        return new FillStatusChangedEvent(UUID.randomUUID(), prescriptionId, UUID.randomUUID(), UUID.randomUUID(),
                "Sai Krupa Medicals", "022-26401234", "Dolo 650", "READY_FOR_PICKUP", "PICKED_UP", null,
                Instant.now().toString());
    }

    private int refillsRemaining(UUID prescriptionId) {
        Integer left = jdbc.queryForObject("SELECT refills_remaining FROM prescriptions WHERE prescription_id = ?",
                Integer.class, prescriptionId.toString());
        return left == null ? -1 : left;
    }

    private int timesProcessed(UUID eventId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM processed_events WHERE event_id = ?",
                Integer.class, eventId.toString());
        return count == null ? 0 : count;
    }

    @Test
    void acceptance3_theSameEventDeliveredTwiceUsesOneRefill() {
        UUID rx = newPrescription();
        UUID eventId = UUID.randomUUID();
        FillStatusChangedEvent event = pickedUp(rx);

        assertThat(events.apply(eventId, event)).isEqualTo(Outcome.APPLIED);
        assertThat(refillsRemaining(rx)).isEqualTo(2);

        assertThat(events.apply(eventId, event)).isEqualTo(Outcome.DUPLICATE);
        assertThat(events.apply(eventId, event)).isEqualTo(Outcome.DUPLICATE);
        assertThat(refillsRemaining(rx)).as("refills left after two repeats").isEqualTo(2);
        assertThat(timesProcessed(eventId)).isEqualTo(1);
    }

    @Test
    void acceptance3_theSameEventOnTwoThreadsAtOnceStillUsesOneRefill() throws Exception {
        UUID rx = newPrescription();
        UUID eventId = UUID.randomUUID();
        FillStatusChangedEvent event = pickedUp(rx);

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> running = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            running.add(pool.submit(() -> {
                go.await();
                try {
                    events.apply(eventId, event);
                } catch (Exception e) {
                    // The loser of the race fails and rolls back. A failed consumer call is tried again by Kafka
                    // and then answers DUPLICATE, so the failure is fine as long as the refill is used once.
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : running) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(refillsRemaining(rx)).as("refills left").isEqualTo(2);
        assertThat(timesProcessed(eventId)).isEqualTo(1);
        assertThat(events.apply(eventId, event)).isEqualTo(Outcome.DUPLICATE);
    }
}
