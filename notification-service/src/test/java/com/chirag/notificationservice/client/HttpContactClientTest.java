package com.chirag.notificationservice.client;

import com.chirag.notificationservice.exception.PatientServiceUnavailableException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The real client against a real little HTTP server on this computer (no mocks): the URL, the token header,
// the JSON, and the retries. The waits between tries are recorded instead of slept.
class HttpContactClientTest {

    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final String CONTACT = "{\"patientId\":\"20000000-0000-4000-8000-000000000001\",\"firstName\":\"Rohan\","
            + "\"lastName\":\"Mehta\",\"email\":\"rohan@example.in\",\"phone\":\"9820012345\",\"active\":true,"
            + "\"preferences\":[{\"channel\":\"EMAIL\",\"enabled\":true,\"reminderDaysBefore\":3},"
            + "{\"channel\":\"SMS\",\"enabled\":false,\"reminderDaysBefore\":3}],\"somethingNew\":1}";

    private HttpServer server;
    private HttpContactClient client;
    private final List<String> seen = new CopyOnWriteArrayList<>();
    private final List<String> auth = new CopyOnWriteArrayList<>();
    private final List<Long> waits = new ArrayList<>();
    private volatile int status = 200;
    private volatile String reply = CONTACT;
    // The first N answers are 503, then the normal status.
    private volatile int failFirst = 0;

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

    private HttpContactClient newClient(String baseUrl) {
        return new HttpContactClient(baseUrl, Duration.ofMillis(500), Duration.ofSeconds(2),
                () -> "the-service-token", 3, 200, waits::add);
    }

    private void handle(HttpExchange ex) throws IOException {
        seen.add(ex.getRequestMethod() + " " + ex.getRequestURI());
        auth.add(ex.getRequestHeaders().getFirst("Authorization"));
        int code = seen.size() <= failFirst ? 503 : status;
        byte[] out = reply.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, out.length);
        ex.getResponseBody().write(out);
        ex.close();
    }

    @Test
    void find_readsTheContact_callsTheRightUrl_andSendsTheServiceToken() {
        Optional<ContactClient.Contact> found = client.find(ROHAN);

        ContactClient.Contact contact = found.orElseThrow();
        assertThat(contact.firstName()).isEqualTo("Rohan");
        assertThat(contact.email()).isEqualTo("rohan@example.in");
        assertThat(contact.active()).isTrue();
        assertThat(contact.preferences()).containsExactly(new ContactClient.Preference("EMAIL", true, 3),
                new ContactClient.Preference("SMS", false, 3));
        assertThat(seen).containsExactly("GET /internal/patients/" + ROHAN + "/contact");
        assertThat(auth).containsExactly("Bearer the-service-token");
        assertThat(waits).isEmpty();
    }

    @Test
    void find_aMissingPreferencesList_isAnEmptyList() {
        reply = "{\"patientId\":\"20000000-0000-4000-8000-000000000001\",\"firstName\":\"Rohan\",\"active\":true}";

        assertThat(client.find(ROHAN).orElseThrow().preferences()).isEmpty();
    }

    @Test
    void find_a404_meansNoSuchPatient_andIsNotRetried() {
        status = 404;
        reply = "{\"message\":\"Patient not found\"}";

        assertThat(client.find(ROHAN)).isEmpty();
        assertThat(seen).hasSize(1);
        assertThat(waits).isEmpty();
    }

    @Test
    void find_aShortOutage_isRetried_withAWaitThatDoubles() {
        failFirst = 2;

        assertThat(client.find(ROHAN)).isPresent();
        assertThat(seen).hasSize(3);
        assertThat(waits).containsExactly(200L, 400L);
    }

    @Test
    void find_aLongOutage_givesUpAfterThreeTries() {
        status = 500;

        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class)
                .hasMessageContaining("500");
        assertThat(seen).hasSize(3);
        assertThat(waits).containsExactly(200L, 400L);
    }

    @Test
    void find_aRefusedToken_isNotRetried() {
        status = 403;

        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class)
                .hasMessageContaining("403");
        assertThat(seen).hasSize(1);
    }

    @Test
    void find_anAnswerThatCannotBeRead_isNotRetried() {
        reply = "this is not json";

        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class);
        assertThat(seen).hasSize(1);
    }

    @Test
    void find_whenNothingListens_triesThreeTimesThenGivesUp() {
        server.stop(0);

        assertThatThrownBy(() -> client.find(ROHAN)).isInstanceOf(PatientServiceUnavailableException.class)
                .hasMessageContaining("cannot be reached");
        assertThat(waits).containsExactly(200L, 400L);
    }
}
