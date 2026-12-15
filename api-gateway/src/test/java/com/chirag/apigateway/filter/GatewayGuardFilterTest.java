package com.chirag.apigateway.filter;

import com.chirag.apigateway.rules.Caller;
import com.chirag.apigateway.rules.TokenCheck;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatewayGuardFilterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), ZoneOffset.UTC);

    // Tokens: "patient" is a patient login, "admin" the operator, anything else is refused.
    private final JwtDecoder decoder = token -> {
        Map<String, Object> claims = new HashMap<>();
        switch (token) {
            case "patient" -> {
                claims.put("sub", "user-1");
                claims.put("role", "PATIENT");
                claims.put("patientId", "pat-1");
            }
            case "admin" -> {
                claims.put("sub", "user-9");
                claims.put("role", "ADMIN");
            }
            default -> throw new IllegalArgumentException("bad token");
        }
        return Jwt.withTokenValue(token).header("alg", "HS256").claims(c -> c.putAll(claims)).build();
    };

    private final GatewayGuardFilter filter = new GatewayGuardFilter(new TokenCheck(decoder), CLOCK);

    private MockServerWebExchange run(FilterTestSupport support, MockServerHttpRequest request) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        filter.filter(exchange, support.chain).block();
        return exchange;
    }

    private static int status(MockServerWebExchange exchange) {
        return exchange.getResponse().getStatusCode().value();
    }

    @Test
    void internalPathsAreNotFoundEvenWithAnOperatorToken() {
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange exchange = run(support, MockServerHttpRequest.get("/internal/patients/123/contact")
                .header("Authorization", "Bearer admin").build());
        assertEquals(404, status(exchange));
        assertFalse(support.reachedTheService());
    }

    @Test
    void aPathWithTricksIsRefused() {
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange exchange = run(support, MockServerHttpRequest.get("/api/v1/auth/../../internal/patients/1/contact")
                .header("Authorization", "Bearer admin").build());
        assertEquals(400, status(exchange));
        assertFalse(support.reachedTheService());
    }

    @Test
    void noTokenMeansUnauthorizedAndTheServiceIsNeverCalled() {
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange exchange = run(support, MockServerHttpRequest.get("/api/v1/patients/me").build());
        assertEquals(401, status(exchange));
        assertFalse(support.reachedTheService());
        assertEquals("Bearer", exchange.getResponse().getHeaders().getFirst("WWW-Authenticate"));
        String body = exchange.getResponse().getBodyAsString().block();
        assertTrue(body.contains("\"status\":401"));
        assertTrue(body.contains("\"path\":\"/api/v1/patients/me\""));
    }

    @Test
    void aForgedTokenIsUnauthorized() {
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange exchange = run(support, MockServerHttpRequest.get("/api/v1/fills")
                .header("Authorization", "Bearer forged").build());
        assertEquals(401, status(exchange));
        assertFalse(support.reachedTheService());
    }

    @Test
    void loginRegisterAndHealthNeedNoToken() {
        for (MockServerHttpRequest request : new MockServerHttpRequest[]{
                MockServerHttpRequest.post("/api/v1/auth/login").build(),
                MockServerHttpRequest.post("/api/v1/auth/register").build(),
                MockServerHttpRequest.get("/actuator/health").build()}) {
            FilterTestSupport support = new FilterTestSupport();
            run(support, request);
            assertTrue(support.reachedTheService(), request.getURI().getPath());
        }
    }

    @Test
    void theBrowsersPermissionCheckPassesWithoutAToken() {
        FilterTestSupport support = new FilterTestSupport();
        run(support, MockServerHttpRequest.options("/api/v1/fills/refill-requests").build());
        assertTrue(support.reachedTheService());
    }

    @Test
    void aGoodTokenGoesOnAndTheCallerIsRemembered() {
        FilterTestSupport support = new FilterTestSupport();
        run(support, MockServerHttpRequest.get("/api/v1/search/pharmacies").header("Authorization", "Bearer patient").build());
        assertTrue(support.reachedTheService());
        Caller caller = support.passedOn.get().getAttribute(GatewayGuardFilter.CALLER);
        assertEquals("pat-1", caller.rateKey());
    }

    @Test
    void theOperatorPathsAreForTheAdminLoginOnly() {
        FilterTestSupport asPatient = new FilterTestSupport();
        MockServerWebExchange refused = run(asPatient, MockServerHttpRequest.post("/api/v1/operator/scheduler/runs")
                .header("Authorization", "Bearer patient").build());
        assertEquals(403, status(refused));
        assertFalse(asPatient.reachedTheService());

        FilterTestSupport asAdmin = new FilterTestSupport();
        run(asAdmin, MockServerHttpRequest.post("/api/v1/operator/scheduler/runs").header("Authorization", "Bearer admin").build());
        assertTrue(asAdmin.reachedTheService());
    }
}
