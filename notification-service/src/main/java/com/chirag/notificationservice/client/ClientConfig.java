package com.chirag.notificationservice.client;

import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.UUID;

// Builds the client for patient-service. It logs in as the SERVICE role: for each call it makes a token that
// lives 2 minutes, signed with the same JWT_SECRET as every other service.
@Configuration
public class ClientConfig {

    // A fixed id that stands for "notification-service" in tokens.
    static final UUID SERVICE_USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000085");

    @Bean
    public ContactClient contactClient(
            JwtIssuer jwtIssuer,
            @Value("${app.clients.patient-service.base-url}") String baseUrl,
            @Value("${app.clients.patient-service.connect-timeout-ms:2000}") long connectMs,
            @Value("${app.clients.patient-service.read-timeout-ms:3000}") long readMs,
            @Value("${app.clients.patient-service.attempts:3}") int attempts,
            @Value("${app.clients.patient-service.backoff-ms:200}") long backoffMs) {
        return new HttpContactClient(baseUrl, Duration.ofMillis(connectMs), Duration.ofMillis(readMs),
                () -> jwtIssuer.issue(SERVICE_USER_ID, Role.SERVICE, null, null, Duration.ofMinutes(2)).value(),
                attempts, backoffMs, Thread::sleep);
    }
}
