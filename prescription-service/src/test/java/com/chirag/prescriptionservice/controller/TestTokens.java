package com.chirag.prescriptionservice.controller;

import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.JwtSecret;
import com.chirag.common.security.Role;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

// Makes REAL login tokens for the web tests, signed with the test secret, so the whole check
// (signature, expiry, issuer, role) runs exactly as it does for a real request.
final class TestTokens {

    // Only for tests. A real secret never goes into the code.
    static final String SECRET = "test-secret-for-web-tests-0123456789-abcdefgh";
    static final String ISSUER = "prescription-refill-system";

    private TestTokens() {
    }

    static String bearer(JwtIssuer issuer, Role role, UUID patientId, UUID pharmacyId) {
        return "Bearer " + issuer.issue(UUID.randomUUID(), role, patientId, pharmacyId, Duration.ofMinutes(5)).value();
    }

    // A token that is well formed and signed, but with a secret this service does not know.
    static String bearerFromAnotherSecret() {
        JwtIssuer stranger = new JwtIssuer(
                JwtSecret.toKey("some-other-secret-that-nobody-here-knows-0123"), ISSUER, Clock.systemUTC());
        return "Bearer " + stranger.issue(UUID.randomUUID(), Role.ADMIN, null, null, Duration.ofMinutes(5)).value();
    }

    // A token that was right once but ended 5 minutes ago.
    static String bearerThatHasExpired() {
        JwtIssuer old = new JwtIssuer(JwtSecret.toKey(SECRET), ISSUER, Clock.offset(Clock.systemUTC(), Duration.ofMinutes(-10)));
        return "Bearer " + old.issue(UUID.randomUUID(), Role.ADMIN, null, null, Duration.ofMinutes(5)).value();
    }
}
