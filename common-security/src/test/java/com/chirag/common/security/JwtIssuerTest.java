package com.chirag.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// A real round trip: a token made by JwtIssuer is checked by JwtVerifier, the way patient-service makes
// tokens and every other service checks them. Real signing, real checking, no mocks.
class JwtIssuerTest {

    private static final String ISSUER = "prescription-refill-system";
    private static final SecretKey KEY = JwtSecret.toKey("test-secret-for-unit-tests-0123456789-abcdef");
    private static final SecretKey OTHER_KEY = JwtSecret.toKey("a-different-secret-for-unit-tests-0123456789");

    private static final UUID USER_ID = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private final JwtIssuer issuer = new JwtIssuer(KEY, ISSUER, Clock.systemUTC());
    private final JwtDecoder decoder = JwtVerifier.decoder(KEY, ISSUER);

    @Test
    void aPatientToken_carriesTheRoleAndThePatientId() {
        JwtIssuer.IssuedToken token = issuer.issue(USER_ID, Role.PATIENT, PATIENT_ID, null, Duration.ofMinutes(5));

        Jwt jwt = decoder.decode(token.value());

        assertThat(jwt.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("PATIENT");
        assertThat(jwt.getClaimAsString("patientId")).isEqualTo(PATIENT_ID.toString());
        assertThat(jwt.getClaimAsString("pharmacyId")).isNull();
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(ISSUER);
        assertThat(jwt.getExpiresAt().getEpochSecond()).isEqualTo(token.expiresAt().getEpochSecond());
    }

    @Test
    void aPharmacyToken_carriesThePharmacyIdAndNoPatientId() {
        JwtIssuer.IssuedToken token = issuer.issue(USER_ID, Role.PHARMACY, null, PHARMACY_ID, Duration.ofMinutes(5));

        Jwt jwt = decoder.decode(token.value());

        assertThat(jwt.getClaimAsString("role")).isEqualTo("PHARMACY");
        assertThat(jwt.getClaimAsString("pharmacyId")).isEqualTo(PHARMACY_ID.toString());
        assertThat(jwt.getClaimAsString("patientId")).isNull();
    }

    @Test
    void theTokenReadsBackAsTheSameCurrentUser() {
        JwtIssuer.IssuedToken token = issuer.issue(USER_ID, Role.PHARMACY, null, PHARMACY_ID, Duration.ofMinutes(5));

        CurrentUser user = CurrentUser.from(decoder.decode(token.value()));

        assertThat(user).isEqualTo(new CurrentUser(USER_ID, Role.PHARMACY, null, PHARMACY_ID));
    }

    @Test
    void anAdminToken_hasNoIds() {
        JwtIssuer.IssuedToken token = issuer.issue(USER_ID, Role.ADMIN, null, null, Duration.ofMinutes(5));

        Jwt jwt = decoder.decode(token.value());

        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(jwt.getClaimAsString("patientId")).isNull();
        assertThat(jwt.getClaimAsString("pharmacyId")).isNull();
    }

    @Test
    void theExpiryIsTheLifetimeAfterNow() {
        JwtIssuer.IssuedToken token = issuer.issue(USER_ID, Role.ADMIN, null, null, Duration.ofMinutes(60));

        assertThat(token.expiresAt()).isAfter(java.time.Instant.now().plus(Duration.ofMinutes(59)));
        assertThat(token.expiresAt()).isBefore(java.time.Instant.now().plus(Duration.ofMinutes(61)));
    }

    @Test
    void aTokenSignedWithAnotherSecret_isRejected() {
        JwtIssuer stranger = new JwtIssuer(OTHER_KEY, ISSUER, Clock.systemUTC());
        String forged = stranger.issue(USER_ID, Role.ADMIN, null, null, Duration.ofMinutes(5)).value();

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void anExpiredToken_isRejected() {
        // Made 10 minutes ago for 5 minutes: it ended 5 minutes ago, well past the small clock allowance.
        Clock tenMinutesAgo = Clock.offset(Clock.systemUTC(), Duration.ofMinutes(-10));
        String old = new JwtIssuer(KEY, ISSUER, tenMinutesAgo)
                .issue(USER_ID, Role.ADMIN, null, null, Duration.ofMinutes(5)).value();

        assertThatThrownBy(() -> decoder.decode(old)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenFromAnotherIssuer_isRejected() {
        String foreign = new JwtIssuer(KEY, "some-other-system", Clock.systemUTC())
                .issue(USER_ID, Role.ADMIN, null, null, Duration.ofMinutes(5)).value();

        assertThatThrownBy(() -> decoder.decode(foreign)).isInstanceOf(JwtException.class);
    }

    @Test
    void aGarbageToken_isRejected() {
        assertThatThrownBy(() -> decoder.decode("this-is-not-a-token")).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenWithTheSignatureCutOff_isRejected() {
        String token = issuer.issue(USER_ID, Role.ADMIN, null, null, Duration.ofMinutes(5)).value();
        String unsigned = token.substring(0, token.lastIndexOf('.') + 1);

        assertThatThrownBy(() -> decoder.decode(unsigned)).isInstanceOf(JwtException.class);
    }
}
