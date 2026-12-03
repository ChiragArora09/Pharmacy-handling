package com.chirag.refillschedulerservice.client;

import com.chirag.refillschedulerservice.exception.ServiceUnavailableException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.function.Supplier;

// The one place that makes HTTP calls to the other services, with the JDK's own client.
// Each call carries a short-lived SERVICE token. Not getting an answer at all (no connection, a timeout)
// is a ServiceUnavailableException. Any answer, even a 404 or a 500, comes back as a Reply for the caller to judge.
public class ServiceHttp {

    public record Reply(int status, String body) {
        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    private final String baseUrl;
    private final String name;
    private final Duration readTimeout;
    private final Supplier<String> tokenSupplier;
    private final HttpClient http;

    public ServiceHttp(String name, String baseUrl, Duration connectTimeout, Duration readTimeout, Supplier<String> tokenSupplier) {
        this.name = name;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.readTimeout = readTimeout;
        this.tokenSupplier = tokenSupplier;
        this.http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
    }

    public String name() {
        return name;
    }

    public Reply get(String pathAndQuery) {
        return send(builder(pathAndQuery).GET().build());
    }

    public Reply postJson(String path, String json) {
        return send(builder(path).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build());
    }

    private HttpRequest.Builder builder(String pathAndQuery) {
        return HttpRequest.newBuilder(URI.create(baseUrl + pathAndQuery))
                .timeout(readTimeout)
                .header("Authorization", "Bearer " + tokenSupplier.get())
                .header("Accept", "application/json");
    }

    private Reply send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            return new Reply(response.statusCode(), response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("The call to " + name + " was interrupted", e);
        } catch (IOException e) {
            throw new ServiceUnavailableException(name + " cannot be reached: " + e.getMessage(), e);
        }
    }
}
