package com.chirag.common.security;

import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The JWT_SECRET text becomes the signing key. A missing or short secret must stop the service at startup.
class JwtSecretTest {

    @Test
    void aMissingSecret_saysHowToSetIt() {
        assertThatThrownBy(() -> JwtSecret.toKey(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET is not set")
                .hasMessageContaining("STEP-3B.md");
    }

    @Test
    void aBlankSecret_isTreatedAsMissing() {
        // application.yml uses ${JWT_SECRET:}, so an unset variable arrives as an empty text.
        assertThatThrownBy(() -> JwtSecret.toKey(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET is not set");
        assertThatThrownBy(() -> JwtSecret.toKey("     "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET is not set");
    }

    @Test
    void aShortSecret_isRefused() {
        String thirtyOne = "a".repeat(JwtSecret.MIN_BYTES - 1);

        assertThatThrownBy(() -> JwtSecret.toKey(thirtyOne))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("too short")
                .hasMessageContaining("32");
    }

    @Test
    void aSecretOfExactly32Characters_isAccepted() {
        String secret = "b".repeat(JwtSecret.MIN_BYTES);

        SecretKey key = JwtSecret.toKey(secret);

        assertThat(key.getAlgorithm()).isEqualTo("HmacSHA256");
        assertThat(key.getEncoded()).isEqualTo(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theLengthIsCountedInBytes_notCharacters() {
        // The rupee sign takes 3 bytes in UTF-8: 10 of them are 30 bytes (too short), 11 are 33 bytes.
        assertThatThrownBy(() -> JwtSecret.toKey("₹".repeat(10))).isInstanceOf(IllegalStateException.class);
        assertThat(JwtSecret.toKey("₹".repeat(11)).getEncoded()).hasSize(33);
    }

    @Test
    void theSameSecretGivesTheSameKeyInEveryService() {
        String secret = "the-same-secret-in-every-service-0123456789";

        assertThat(JwtSecret.toKey(secret).getEncoded()).isEqualTo(JwtSecret.toKey(secret).getEncoded());
    }
}
