package com.chirag.common.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

// Makes signed login tokens (JWTs). patient-service uses it when someone logs in.
// A token carries: sub (the user id), role, and patientId or pharmacyId.
public class JwtIssuer {

    public record IssuedToken(String value, Instant expiresAt) {
    }

    private final JwtEncoder encoder;
    private final String issuer;
    private final Clock clock;

    public JwtIssuer(SecretKey key, String issuer, Clock clock) {
        // The signing key is the shared secret, wrapped as a one-key JWK set (the same way Spring's own tests do it).
        JWKSet keys = new JWKSet(List.<JWK>of(new OctetSequenceKey.Builder(key).build()));
        JWKSource<SecurityContext> keySource = (selector, context) -> selector.select(keys);
        this.encoder = new NimbusJwtEncoder(keySource);
        this.issuer = issuer;
        this.clock = clock;
    }

    public IssuedToken issue(UUID userId, Role role, UUID patientId, UUID pharmacyId, Duration lifetime) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(lifetime);

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("role", role.name());
        if (patientId != null) {
            claims.claim("patientId", patientId.toString());
        }
        if (pharmacyId != null) {
            claims.claim("pharmacyId", pharmacyId.toString());
        }

        // The header must say HS256. Without it the encoder assumes RS256 and cannot find a key.
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        Jwt jwt = encoder.encode(JwtEncoderParameters.from(header, claims.build()));
        return new IssuedToken(jwt.getTokenValue(), expiresAt);
    }
}
