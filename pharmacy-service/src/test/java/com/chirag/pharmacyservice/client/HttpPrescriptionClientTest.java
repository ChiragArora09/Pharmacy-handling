package com.chirag.pharmacyservice.client;

import com.chirag.pharmacyservice.exception.PrescriptionRejectedException;
import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import com.chirag.pharmacyservice.exception.ResourceNotFoundException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The real client against a real little HTTP server on this computer (no mocks), so the URLs, the token header,
// the JSON and the error handling are all exercised.
class HttpPrescriptionClientTest {

    private static final UUID RX = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID SAI_KRUPA = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private HttpServer server;
    private HttpPrescriptionClient client;
    private final List<String> seen = new ArrayList<>();
    private final List<String> auth = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private volatile int status = 200;
    private volatile String reply = "{}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        client = newClient("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private HttpPrescriptionClient newClient(String baseUrl) {
        return new HttpPrescriptionClient(baseUrl, Duration.ofMillis(500), Duration.ofSeconds(2),
                () -> "the-service-token", new SimpleCircuitBreaker(3, Duration.ofSeconds(30), Clock.systemUTC()));
    }

    private void handle(HttpExchange ex) throws IOException {
        seen.add(ex.getRequestMethod() + " " + ex.getRequestURI());
        auth.add(ex.getRequestHeaders().getFirst("Authorization"));
        bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] out = reply.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, out.length == 0 ? -1 : out.length);
        if (out.length > 0) {
            ex.getResponseBody().write(out);
        }
        ex.close();
    }

    @Test
    void checkEligibility_readsTheAnswer_andSendsTheServiceToken() {
        reply = """
                {"prescriptionId":"b0000000-0000-4000-8000-000000000001","eligible":true,"reason":"ELIGIBLE",
                 "message":"A refill can be requested.","fillType":"REFILL",
                 "patientId":"20000000-0000-4000-8000-000000000001","pharmacyId":"10000000-0000-4000-8000-000000000001",
                 "medication":{"medicationId":14,"name":"Dolo 650","genericName":"paracetamol","strength":"650 mg","form":"tablet","drugKey":"paracetamol:650mg:tablet","isControlled":false},
                 "refillsRemaining":3,"someFieldWeDoNotKnow":"ignored"}
                """;

        Eligibility e = client.checkEligibility(RX);

        assertThat(e.eligible()).isTrue();
        assertThat(e.fillType()).isEqualTo("REFILL");
        assertThat(e.patientId()).isEqualTo(ROHAN);
        assertThat(e.pharmacyId()).isEqualTo(SAI_KRUPA);
        assertThat(e.medication().name()).isEqualTo("Dolo 650");
        assertThat(seen).containsExactly("GET /api/v1/prescriptions/" + RX + "/refill-eligibility");
        assertThat(auth).containsExactly("Bearer the-service-token");
    }

    @Test
    void checkEligibility_forAnUnknownPrescription_isNotFound() {
        status = 404;
        reply = "{\"message\":\"Prescription not found\"}";
        assertThatThrownBy(() -> client.checkEligibility(RX)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void pauseAndResume_postToTheInternalEndpoints() {
        client.pauseReminders(RX);
        client.resumeReminders(RX);
        assertThat(seen).containsExactly(
                "POST /internal/prescriptions/" + RX + "/pause-reminders",
                "POST /internal/prescriptions/" + RX + "/resume-reminders");
    }

    @Test
    void recordFill_sendsThePickupDate() {
        client.recordFill(RX, LocalDate.of(2026, 11, 27));
        assertThat(seen).containsExactly("POST /api/v1/prescriptions/" + RX + "/fill");
        assertThat(bodies.get(0)).isEqualTo("{\"filledDate\":\"2026-11-27\"}");
    }

    @Test
    void aRefusal_carriesThePrescriptionServicesMessage() {
        status = 400;
        reply = "{\"message\":\"Cannot fill a prescription with status CANCELLED\"}";
        assertThatThrownBy(() -> client.recordFill(RX, LocalDate.of(2026, 11, 27)))
                .isInstanceOf(PrescriptionRejectedException.class)
                .hasMessageContaining("Cannot fill a prescription with status CANCELLED");
    }

    @Test
    void drugKeyExists_isTrueFor200_andFalseFor404_andTheKeyIsEncoded() {
        assertThat(client.drugKeyExists("paracetamol:650mg:tablet")).isTrue();
        status = 404;
        assertThat(client.drugKeyExists("nothing:1mg:tablet")).isFalse();
        assertThat(seen.get(0)).isEqualTo("GET /internal/medications/by-drug-key?drugKey=paracetamol%3A650mg%3Atablet");
    }

    @Test
    void aServerError_means_notAnswering() {
        status = 500;
        reply = "{}";
        assertThatThrownBy(() -> client.pauseReminders(RX)).isInstanceOf(PrescriptionServiceUnavailableException.class);
    }

    @Test
    void whenNothingListens_itIsNotAnswering_andTheBreakerOpensAfterThreeTries() {
        int deadPort = server.getAddress().getPort();
        server.stop(0);
        HttpPrescriptionClient lonely = newClient("http://127.0.0.1:" + deadPort);

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> lonely.pauseReminders(RX)).isInstanceOf(PrescriptionServiceUnavailableException.class);
        }
        assertThatThrownBy(() -> lonely.pauseReminders(RX))
                .isInstanceOf(PrescriptionServiceUnavailableException.class)
                .hasMessageContaining("circuit breaker is open");
    }
}
