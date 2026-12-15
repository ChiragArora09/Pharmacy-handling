package com.chirag.apigateway.rules;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

// Checks the login token at the door: right signature (same JWT_SECRET as the services), not expired,
// our issuer, and it names a user and a role. Who may do what is still decided inside each service,
// which checks the same token again. The gateway only keeps out calls that are clearly not logged in.
public final class TokenCheck {

    public enum Status { OK, MISSING, INVALID }

    public record Result(Status status, Caller caller) {
        static Result of(Status status) {
            return new Result(status, null);
        }

        public boolean ok() {
            return status == Status.OK;
        }
    }

    // HS256 needs a key of at least 32 bytes, the same rule as in common-security.
    private static final int MIN_BYTES = 32;

    private final JwtDecoder decoder;

    public TokenCheck(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    // Builds the check from the JWT_SECRET text. A missing or short secret stops the gateway at start-up.
    public static TokenCheck forSecret(String secret, String issuer) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is not set. Set it as described in STEP-3B.md, then close and reopen IntelliJ.");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_BYTES) {
            throw new IllegalStateException("JWT_SECRET is too short: it needs at least " + MIN_BYTES + " characters.");
        }
        SecretKey key = new SecretKeySpec(bytes, "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return new TokenCheck(decoder);
    }

    // authorization is the value of the Authorization header, "Bearer <token>".
    public Result check(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return Result.of(Status.MISSING);
        }
        if (!authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return Result.of(Status.INVALID);
        }
        String token = authorization.substring(7).trim();
        if (token.isEmpty()) {
            return Result.of(Status.INVALID);
        }
        try {
            Jwt jwt = decoder.decode(token);
            String userId = jwt.getSubject();
            String role = jwt.getClaimAsString("role");
            if (userId == null || userId.isBlank() || role == null || role.isBlank()) {
                return Result.of(Status.INVALID);
            }
            return new Result(Status.OK, new Caller(userId, role, jwt.getClaimAsString("patientId")));
        } catch (RuntimeException ex) {
            // Bad signature, expired, wrong issuer, not a token at all. The reason is not told to the caller.
            return Result.of(Status.INVALID);
        }
    }
}
