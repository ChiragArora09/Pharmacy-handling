package com.chirag.common.security;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

// Turns the JWT_SECRET text into the signing key. Every service reads the same text, so a token
// made by patient-service is accepted by the others. The text is never written in the code or
// in the repository: it comes from the JWT_SECRET environment variable.
public final class JwtSecret {

    // HS256 needs a key of at least 256 bits, which is 32 bytes.
    public static final int MIN_BYTES = 32;

    private JwtSecret() {
    }

    public static SecretKey toKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET is not set. Set it as described in STEP-3B.md, then close and reopen IntelliJ.");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET is too short: it needs at least " + MIN_BYTES + " characters. "
                            + "Set a longer one as described in STEP-3B.md.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
