package com.chirag.prescriptionservice.client;

import com.chirag.prescriptionservice.exception.PatientServiceUnavailableException;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The real client against a real little HTTP server on this computer (no mocks), so the URL, the token header,
// the JSON and the error handling are all exercised.
class HttpPatientClientTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");

    private HttpServer server;
    private HttpPatientClient client;
    private final List<String> seen = new ArrayList<>();
    private final List<String> auth = new ArrayList<>();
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

    private HttpPatientClient newClient(String baseUrl) {
        return new HttpPatientClient(baseUrl, Duration.ofMillis(500), Duration.ofSeconds(2),
                () -> "the-service-token", new SimpleCircuitBreaker(3, Duration.ofSeconds(30), Clock.systemUTC()));
    }

    private void handle(HttpExchange ex) throws IOException {
        seen.add(ex.getRequestMethod() + " " + ex.getRequestURI());
        auth.add(ex.getRequestHeaders().getFirst("Authorization"));
        byte[] out = reply.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, out.length == 0 ? -1 : out.length);
        if (out.length > 0) {
            ex.getResponseBody().write(out);
        }
        ex.close();
    }

    @Test
    void find_readsTheAnswer_callsTheRightUrl_andSendsTheServiceToken() {
        reply = "{\"patientId\":\"20000000-0000-4000-8000-000000000001\",\"active\":true,\"somethingNew\":1}";

        Optional<PatientClient.PatientStatus> found = client.find(ROHAN);

        assertThat(found).contains(new PatientClient.PatientStatus(ROHAN, true));
        assertThat(seen).containsExactly("GET /internal/patients/" + ROHAN + "/status");
        assertThat(auth).containsExactly("Bearer the-service-token");
    }

    @Test
    void find_aSwitchedOffAccount_comesBackInactive() {
        reply = "{\"patientId\":\"20000000-0000-4000-8000-000000000001\",\"active\":false}";

        assertThat(client.find(ROHAN).orElseThrow().active()).isFalse();
    }

    @Test
    void find_a404_meansNoSuchPatient_andIsNotAFailure() {
        status = 404;
        reply = "{\"message\":\"Patient not found\"}";

        assertThat(client.find(ROHAN)).isEmpty();
        assertThat(client.find(ROHAN)).isEmpty();
        assertThat(client.find(ROHAN)).isEmpty();
        // Three 404s in a row did not open the breaker: the fourth call still reaches the server.
        assertThat(client.find(ROHAN)).isEmpty();
        assertThat(seen).hasSize(4);
    }

    @Test
    void find_a500_meansNotAnswering() {
        status = 500;

        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class);
    }

    @Test
    void find_aRefusedToken_isTreatedAsNotAnswering() {
        status = 403;

        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class)
                .hasMessageContaining("403");
    }

    @Test
    void find_anAnswerThatCannotBeRead_isNotAnswering() {
        reply = "this is not json";

        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class);
    }

    @Test
    void find_whenNothingListens_isNotAnswering_andAfterThreeFailuresTheBreakerAnswersAtOnce() {
        server.stop(0);

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class);
        }
        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class)
                .hasMessageContaining("circuit breaker is open");
    }
}
