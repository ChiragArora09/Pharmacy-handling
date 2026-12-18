package com.health.apigateway.rules;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenCheckTest {

    private static Jwt jwt(Map<String, Object> claims) {
        return Jwt.withTokenValue("t").header("alg", "HS256").claims(c -> c.putAll(claims)).build();
    }

    // A decoder that accepts only the text "good" and is told what the token says.
    private static TokenCheck checkWith(Map<String, Object> claims) {
        JwtDecoder decoder = token -> {
            if (!token.equals("good")) {
                throw new IllegalArgumentException("bad signature");
            }
            return jwt(claims);
        };
        return new TokenCheck(decoder);
    }

    @Test
    void aGoodPatientTokenGivesTheCaller() {
        TokenCheck check = checkWith(Map.of("sub", "user-1", "role", "PATIENT", "patientId", "pat-1"));
        TokenCheck.Result result = check.check("Bearer good");
        assertTrue(result.ok());
        assertEquals("user-1", result.caller().userId());
        assertEquals("PATIENT", result.caller().role());
        assertEquals("pat-1", result.caller().patientId());
    }

    @Test
    void anAdminTokenIsRecognised() {
        TokenCheck check = checkWith(Map.of("sub", "user-9", "role", "ADMIN"));
        TokenCheck.Result result = check.check("bearer good");
        assertTrue(result.ok());
        assertTrue(result.caller().isAdmin());
        assertNull(result.caller().patientId());
    }

    @Test
    void noHeaderIsMissing() {
        TokenCheck check = checkWith(Map.of("sub", "u", "role", "PATIENT"));
        assertEquals(TokenCheck.Status.MISSING, check.check(null).status());
        assertEquals(TokenCheck.Status.MISSING, check.check("  ").status());
    }

    @Test
    void aWrongSchemeOrBadTokenIsInvalid() {
        TokenCheck check = checkWith(Map.of("sub", "u", "role", "PATIENT"));
        assertEquals(TokenCheck.Status.INVALID, check.check("Basic abc").status());
        assertEquals(TokenCheck.Status.INVALID, check.check("Bearer ").status());
        assertEquals(TokenCheck.Status.INVALID, check.check("Bearer forged").status());
    }

    @Test
    void aSignedTokenWithoutAUserOrRoleIsInvalid() {
        assertEquals(TokenCheck.Status.INVALID, checkWith(Map.of("role", "PATIENT")).check("Bearer good").status());
        assertEquals(TokenCheck.Status.INVALID, checkWith(Map.of("sub", "u")).check("Bearer good").status());
    }

    @Test
    void aMissingOrShortSecretStopsTheGatewayAtStartUp() {
        assertThrows(IllegalStateException.class, () -> TokenCheck.forSecret("", "prescription-refill-system"));
        assertThrows(IllegalStateException.class, () -> TokenCheck.forSecret("too-short", "prescription-refill-system"));
    }
}
