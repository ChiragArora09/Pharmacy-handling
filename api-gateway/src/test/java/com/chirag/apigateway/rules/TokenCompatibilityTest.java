package com.chirag.apigateway.rules;

import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.JwtSecret;
import com.chirag.common.security.Role;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Proves the gateway accepts a token made by the same code that patient-service uses to log people in,
// and refuses a token made with another secret or an old one.
class TokenCompatibilityTest {

    private static final String SECRET = "a-test-secret-that-is-at-least-32-chars-long";
    private static final String ISSUER = "prescription-refill-system";

    private JwtIssuer issuer(String secret, Instant now) {
        return new JwtIssuer(JwtSecret.toKey(secret), ISSUER, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void aTokenFromPatientServiceIsAccepted() {
        UUID user = UUID.randomUUID();
        UUID patient = UUID.randomUUID();
        String token = issuer(SECRET, Instant.now()).issue(user, Role.PATIENT, patient, null, Duration.ofMinutes(60)).value();

        TokenCheck.Result result = TokenCheck.forSecret(SECRET, ISSUER).check("Bearer " + token);

        assertTrue(result.ok());
        assertEquals(user.toString(), result.caller().userId());
        assertEquals("PATIENT", result.caller().role());
        assertEquals(patient.toString(), result.caller().patientId());
    }

    @Test
    void aTokenMadeWithAnotherSecretIsRefused() {
        String token = issuer("another-secret-that-is-also-32-chars-long!", Instant.now())
                .issue(UUID.randomUUID(), Role.ADMIN, null, null, Duration.ofMinutes(60)).value();
        assertEquals(TokenCheck.Status.INVALID, TokenCheck.forSecret(SECRET, ISSUER).check("Bearer " + token).status());
    }

    @Test
    void anExpiredTokenIsRefused() {
        String token = issuer(SECRET, Instant.now().minus(Duration.ofHours(3)))
                .issue(UUID.randomUUID(), Role.PATIENT, UUID.randomUUID(), null, Duration.ofMinutes(60)).value();
        assertEquals(TokenCheck.Status.INVALID, TokenCheck.forSecret(SECRET, ISSUER).check("Bearer " + token).status());
    }
}
