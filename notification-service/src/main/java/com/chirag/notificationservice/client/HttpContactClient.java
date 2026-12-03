package com.chirag.notificationservice.client;

import com.chirag.notificationservice.exception.PatientServiceUnavailableException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

// Talks to patient-service with the JDK's own HTTP client. Each call carries a short-lived SERVICE token.
//
// A call that does not get an answer (no connection, a timeout, or a 5xx) is tried again after a short wait that
// doubles each time. A 404 is an answer ("no such patient") and is never retried. A 401 or 403 is not retried either:
// the same token would be refused again.
public class HttpContactClient implements ContactClient {

    private final String baseUrl;
    private final Duration readTimeout;
    private final Supplier<String> tokenSupplier;
    private final int attempts;
    private final long backoffMs;
    private final Sleeper sleeper;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    // So a test does not really wait.
    public interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    public HttpContactClient(String baseUrl, Duration connectTimeout, Duration readTimeout,
                             Supplier<String> tokenSupplier, int attempts, long backoffMs, Sleeper sleeper) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.readTimeout = readTimeout;
        this.tokenSupplier = tokenSupplier;
        this.attempts = Math.max(1, attempts);
        this.backoffMs = backoffMs;
        this.sleeper = sleeper;
        this.http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
    }

    @Override
    public Optional<Contact> find(UUID patientId) {
        PatientServiceUnavailableException last = null;
        long wait = backoffMs;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return findOnce(patientId);
            } catch (RetryableFailure e) {
                last = new PatientServiceUnavailableException(e.getMessage(), e);
                if (attempt < attempts) {
                    pause(wait);
                    wait *= 2;
                }
            }
        }
        throw last;
    }

    private Optional<Contact> findOnce(UUID patientId) {
        HttpResponse<String> response = send("/internal/patients/" + patientId + "/contact");
        int status = response.statusCode();
        if (status == 404) {
            return Optional.empty();
        }
        if (status >= 500) {
            throw new RetryableFailure("patient-service answered " + status);
        }
        if (status < 200 || status >= 300) {
            // 401, 403 and others: asking again would give the same answer.
            throw new PatientServiceUnavailableException("patient-service refused the request: " + status);
        }
        try {
            return Optional.of(json.readValue(response.body(), Contact.class));
        } catch (IOException e) {
            throw new PatientServiceUnavailableException("patient-service sent an answer that cannot be read", e);
        }
    }

    private HttpResponse<String> send(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(readTimeout)
                .header("Authorization", "Bearer " + tokenSupplier.get())
                .header("Accept", "application/json")
                .GET().build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PatientServiceUnavailableException("The call to patient-service was interrupted", e);
        } catch (IOException e) {
            throw new RetryableFailure("patient-service cannot be reached: " + e.getMessage());
        }
    }

    private void pause(long millis) {
        try {
            sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PatientServiceUnavailableException("The wait before trying patient-service again was interrupted", e);
        }
    }

    // Internal signal: this attempt failed in a way that is worth trying again.
    private static class RetryableFailure extends RuntimeException {
        RetryableFailure(String message) {
            super(message);
        }
    }
}
