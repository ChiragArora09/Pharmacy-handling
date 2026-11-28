package com.chirag.pharmacyservice.client;

import com.chirag.pharmacyservice.exception.PrescriptionRejectedException;
import com.chirag.pharmacyservice.exception.PrescriptionServiceUnavailableException;
import com.chirag.pharmacyservice.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;

// Talks to prescription-service with the JDK's own HTTP client, through the circuit breaker.
// Each call carries a short-lived SERVICE token (made by tokenSupplier).
public class HttpPrescriptionClient implements PrescriptionClient {

    private final String baseUrl;
    private final Duration readTimeout;
    private final Supplier<String> tokenSupplier;
    private final SimpleCircuitBreaker breaker;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public HttpPrescriptionClient(String baseUrl, Duration connectTimeout, Duration readTimeout,
                                  Supplier<String> tokenSupplier, SimpleCircuitBreaker breaker) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.readTimeout = readTimeout;
        this.tokenSupplier = tokenSupplier;
        this.breaker = breaker;
        this.http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
    }

    @Override
    public Eligibility checkEligibility(UUID prescriptionId) {
        Reply reply = breaker.call(() -> send("GET", "/api/v1/prescriptions/" + prescriptionId + "/refill-eligibility", null));
        if (reply.status == 404) {
            throw new ResourceNotFoundException("Prescription not found: " + prescriptionId);
        }
        requireSuccess(reply);
        try {
            return json.readValue(reply.body, Eligibility.class);
        } catch (IOException e) {
            throw new PrescriptionServiceUnavailableException("prescription-service sent an answer that cannot be read", e);
        }
    }

    @Override
    public void pauseReminders(UUID prescriptionId) {
        post("/internal/prescriptions/" + prescriptionId + "/pause-reminders", null);
    }

    @Override
    public void resumeReminders(UUID prescriptionId) {
        post("/internal/prescriptions/" + prescriptionId + "/resume-reminders", null);
    }

    @Override
    public void recordFill(UUID prescriptionId, LocalDate filledDate) {
        post("/api/v1/prescriptions/" + prescriptionId + "/fill", "{\"filledDate\":\"" + filledDate + "\"}");
    }

    @Override
    public boolean drugKeyExists(String drugKey) {
        String path = "/internal/medications/by-drug-key?drugKey=" + URLEncoder.encode(drugKey, StandardCharsets.UTF_8);
        Reply reply = breaker.call(() -> send("GET", path, null));
        if (reply.status == 404) {
            return false;
        }
        requireSuccess(reply);
        return true;
    }

    // ------------------------------------------------------------------ plumbing

    private void post(String path, String body) {
        Reply reply = breaker.call(() -> send("POST", path, body));
        if (reply.status == 404) {
            throw new ResourceNotFoundException("Prescription not found");
        }
        requireSuccess(reply);
    }

    // A 5xx answer counts as "not answering" (it trips the breaker). A 4xx answer is a refusal.
    private void requireSuccess(Reply reply) {
        if (reply.status >= 200 && reply.status < 300) {
            return;
        }
        if (reply.status >= 500) {
            throw new PrescriptionServiceUnavailableException("prescription-service answered " + reply.status);
        }
        throw new PrescriptionRejectedException("prescription-service refused: " + messageOf(reply));
    }

    private String messageOf(Reply reply) {
        try {
            JsonNode node = json.readTree(reply.body);
            if (node != null && node.hasNonNull("message")) {
                return node.get("message").asText();
            }
        } catch (IOException ignored) {
            // fall through
        }
        return "HTTP " + reply.status;
    }

    // Sends one request. A 5xx answer is thrown here (inside the breaker) so it counts as a failure;
    // every other answer is handed back to the caller.
    private Reply send(String method, String path, String body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(readTimeout)
                .header("Authorization", "Bearer " + tokenSupplier.get())
                .header("Accept", "application/json");
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));

        HttpResponse<String> response;
        try {
            response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PrescriptionServiceUnavailableException("The call to prescription-service was interrupted", e);
        } catch (IOException e) {
            throw new PrescriptionServiceUnavailableException("prescription-service cannot be reached: " + e.getMessage(), e);
        }
        if (response.statusCode() >= 500) {
            throw new PrescriptionServiceUnavailableException("prescription-service answered " + response.statusCode());
        }
        return new Reply(response.statusCode(), response.body());
    }

    private record Reply(int status, String body) {
    }
}
