package com.chirag.refillschedulerservice.client;

import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;

// Builds the clients for the other three services. The scheduler logs in as the SERVICE role: for each call it makes
// a token that lives 2 minutes, signed with the same JWT_SECRET as every other service.
@Configuration
public class ClientConfig {

    // A fixed id that stands for "refill-scheduler-service" in tokens.
    static final UUID SERVICE_USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000084");

    private static ServiceHttp http(JwtIssuer jwtIssuer, String name, String baseUrl, long connectMs, long readMs) {
        Supplier<String> token = () -> jwtIssuer.issue(SERVICE_USER_ID, Role.SERVICE, null, null, Duration.ofMinutes(2)).value();
        return new ServiceHttp(name, baseUrl, Duration.ofMillis(connectMs), Duration.ofMillis(readMs), token);
    }

    @Bean
    public DueClient dueClient(JwtIssuer jwtIssuer,
                               @Value("${app.clients.prescription-service.base-url}") String baseUrl,
                               @Value("${app.clients.connect-timeout-ms:2000}") long connectMs,
                               @Value("${app.clients.read-timeout-ms:5000}") long readMs) {
        return new HttpClients.Due(http(jwtIssuer, "prescription-service", baseUrl, connectMs, readMs));
    }

    @Bean
    public PharmacyClient pharmacyClient(JwtIssuer jwtIssuer,
                                         @Value("${app.clients.pharmacy-service.base-url}") String baseUrl,
                                         @Value("${app.clients.connect-timeout-ms:2000}") long connectMs,
                                         @Value("${app.clients.read-timeout-ms:5000}") long readMs) {
        return new HttpClients.Pharmacies(http(jwtIssuer, "pharmacy-service", baseUrl, connectMs, readMs));
    }

    @Bean
    public NotificationClient notificationClient(JwtIssuer jwtIssuer,
                                                 @Value("${app.clients.notification-service.base-url}") String baseUrl,
                                                 @Value("${app.clients.connect-timeout-ms:2000}") long connectMs,
                                                 @Value("${app.clients.read-timeout-ms:5000}") long readMs) {
        return new HttpClients.Notifications(http(jwtIssuer, "notification-service", baseUrl, connectMs, readMs));
    }
}
