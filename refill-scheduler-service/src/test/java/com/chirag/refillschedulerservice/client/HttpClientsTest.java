package com.chirag.refillschedulerservice.client;

import com.chirag.refillschedulerservice.client.DueClient.DuePage;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderCall;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderOutcome;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderRejectedException;
import com.chirag.refillschedulerservice.exception.ServiceUnavailableException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The real clients against a real little HTTP server on this computer (no mocks).
class HttpClientsTest {

    private static final UUID MUMBAI = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID ROHAN = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID RX = UUID.fromString("30000000-0000-4000-8000-000000000001");

    private HttpServer server;
    private ServiceHttp http;
    private final List<String> seen = new CopyOnWriteArrayList<>();
    private final List<String> auth = new CopyOnWriteArrayList<>();
    private final List<String> bodies = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private volatile String reply = "{}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        http = new ServiceHttp("the-other-service", "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofMillis(500), Duration.ofSeconds(2), () -> "the-service-token");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void handle(HttpExchange ex) throws IOException {
        seen.add(ex.getRequestMethod() + " " + ex.getRequestURI());
        auth.add(ex.getRequestHeaders().getFirst("Authorization"));
        bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] out = reply.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, out.length);
        ex.getResponseBody().write(out);
        ex.close();
    }

    @Test
    void due_asksForTheWindowAndThePage_readsTheItems_andSendsTheToken() {
        reply = "{\"content\":[{\"prescriptionId\":\"" + RX + "\",\"patientId\":\"" + ROHAN + "\",\"pharmacyId\":\"" + MUMBAI + "\","
                + "\"rxNumber\":\"RX-1\",\"medication\":{\"name\":\"Dolo 650\",\"genericName\":\"paracetamol\",\"uses\":[\"Fever\"]},"
                + "\"nextRefillDueDate\":\"2026-12-06\",\"refillsRemaining\":2,\"reason\":\"REFILL_DUE\"}],\"page\":1,\"size\":50,"
                + "\"totalElements\":51,\"totalPages\":2,\"last\":true}";

        DuePage page = new HttpClients.Due(http).findDue(LocalDate.of(2026, 11, 19), LocalDate.of(2026, 12, 10), 1, 50);

        assertThat(seen).containsExactly("GET /api/v1/prescriptions/due?from=2026-11-19&to=2026-12-10&page=1&size=50");
        assertThat(auth).containsExactly("Bearer the-service-token");
        assertThat(page.last()).isTrue();
        DueClient.DueItem item = page.content().get(0);
        assertThat(item.patientId()).isEqualTo(ROHAN);
        assertThat(item.medication().name()).isEqualTo("Dolo 650");
        assertThat(item.nextRefillDueDate()).isEqualTo("2026-12-06");
        assertThat(item.reason()).isEqualTo("REFILL_DUE");
    }

    @Test
    void due_anErrorAnswer_isNotAvailable() {
        status = 403;

        assertThatThrownBy(() -> new HttpClients.Due(http).findDue(LocalDate.now(), LocalDate.now(), 0, 10))
                .isInstanceOf(ServiceUnavailableException.class).hasMessageContaining("403");
    }

    @Test
    void pharmacy_readsNameAndPhone_andIgnoresTheRest() {
        reply = "{\"pharmacyId\":\"" + MUMBAI + "\",\"name\":\"Sai Krupa Chemists\",\"phone\":\"022-26401234\",\"city\":\"Mumbai\",\"hours\":[]}";

        Optional<PharmacyClient.PharmacyInfo> found = new HttpClients.Pharmacies(http).find(MUMBAI);

        assertThat(found).contains(new PharmacyClient.PharmacyInfo(MUMBAI, "Sai Krupa Chemists", "022-26401234"));
        assertThat(seen).containsExactly("GET /api/v1/pharmacies/" + MUMBAI);
    }

    @Test
    void pharmacy_a404_isEmpty_anda500_isNotAvailable() {
        status = 404;
        assertThat(new HttpClients.Pharmacies(http).find(MUMBAI)).isEmpty();

        status = 500;
        assertThatThrownBy(() -> new HttpClients.Pharmacies(http).find(MUMBAI)).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void remind_postsTheJson_andReadsTheOutcome() {
        reply = "{\"stage\":\"LEAD\",\"notYet\":false,\"sent\":1,\"duplicate\":0,\"skipped\":0,\"failed\":0}";
        ReminderCall call = new ReminderCall(ROHAN, RX, "REFILL_DUE", "2026-12-06", "Dolo 650",
                "Sai Krupa Chemists", "022-26401234", "2026-12-03");

        ReminderOutcome outcome = new HttpClients.Notifications(http).remind(call);

        assertThat(outcome).isEqualTo(new ReminderOutcome("LEAD", false, 1, 0, 0, 0));
        assertThat(seen).containsExactly("POST /internal/notifications/reminders");
        assertThat(auth).containsExactly("Bearer the-service-token");
        String body = bodies.get(0);
        assertThat(body).contains("\"patientId\":\"" + ROHAN + "\"").contains("\"prescriptionId\":\"" + RX + "\"")
                .contains("\"reason\":\"REFILL_DUE\"").contains("\"dueDate\":\"2026-12-06\"")
                .contains("\"medicationName\":\"Dolo 650\"").contains("\"scanDate\":\"2026-12-03\"");
    }

    @Test
    void remind_a4xx_isRejectedForThatOneReminder_anda5xx_isNotAvailable() {
        ReminderCall call = new ReminderCall(ROHAN, RX, "REFILL_DUE", "2026-12-06", "Dolo 650", "P", "1", "2026-12-03");
        HttpClients.Notifications notifications = new HttpClients.Notifications(http);

        status = 404;
        assertThatThrownBy(() -> notifications.remind(call)).isInstanceOf(ReminderRejectedException.class).hasMessageContaining("404");
        status = 400;
        assertThatThrownBy(() -> notifications.remind(call)).isInstanceOf(ReminderRejectedException.class);
        status = 503;
        assertThatThrownBy(() -> notifications.remind(call)).isInstanceOf(ServiceUnavailableException.class);
        status = 401;
        assertThatThrownBy(() -> notifications.remind(call)).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void whenNothingListens_itIsNotAvailable() {
        server.stop(0);

        assertThatThrownBy(() -> new HttpClients.Pharmacies(http).find(MUMBAI)).isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("cannot be reached");
    }

    @Test
    void anAnswerThatCannotBeRead_isNotAvailable() {
        reply = "this is not json";

        assertThatThrownBy(() -> new HttpClients.Pharmacies(http).find(MUMBAI)).isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("cannot be read");
    }
}
