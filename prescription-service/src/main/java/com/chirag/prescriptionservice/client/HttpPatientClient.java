package com.chirag.prescriptionservice.client;

import com.chirag.prescriptionservice.exception.PatientServiceUnavailableException;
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

// Talks to patient-service with the JDK's own HTTP client, through the circuit breaker.
// Each call carries a short-lived SERVICE token (made by tokenSupplier).
public class HttpPatientClient implements PatientClient {

    private final String baseUrl;
    private final Duration readTimeout;
    private final Supplier<String> tokenSupplier;
    private final SimpleCircuitBreaker breaker;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public HttpPatientClient(String baseUrl, Duration connectTimeout, Duration readTimeout,
                             Supplier<String> tokenSupplier, SimpleCircuitBreaker breaker) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.readTimeout = readTimeout;
        this.tokenSupplier = tokenSupplier;
        this.breaker = breaker;
        this.http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
    }

    @Override
    public Optional<PatientStatus> find(UUID patientId) {
        return breaker.call(() -> {
            HttpResponse<String> response = send("/internal/patients/" + patientId + "/status");
            int status = response.statusCode();
            if (status == 404) {
                return Optional.empty();
            }
            if (status < 200 || status >= 300) {
                // 5xx, or a 401/403 (our token was not accepted): patient-service cannot give an answer.
                throw new PatientServiceUnavailableException("patient-service answered " + status);
            }
            try {
                return Optional.of(json.readValue(response.body(), PatientStatus.class));
            } catch (IOException e) {
                throw new PatientServiceUnavailableException("patient-service sent an answer that cannot be read", e);
            }
        });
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
            throw new PatientServiceUnavailableException("patient-service cannot be reached: " + e.getMessage(), e);
        }
    }
}
