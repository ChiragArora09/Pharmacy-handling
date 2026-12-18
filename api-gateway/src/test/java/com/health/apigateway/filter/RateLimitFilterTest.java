package com.health.apigateway.filter;

import com.health.apigateway.rules.Caller;
import com.health.apigateway.rules.RateDecision;
import com.health.apigateway.rules.RateRule;
import com.health.apigateway.rules.RateRules;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitFilterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), ZoneOffset.UTC);
    private static final long NOW = CLOCK.instant().getEpochSecond();

    // Counts in memory, like Redis would, and remembers who was counted under which rule.
    static class MemoryLimiter implements RateLimiter {
        final Map<String, Long> counts = new HashMap<>();
        final List<String> who = new ArrayList<>();

        @Override
        public Mono<RateDecision> hit(RateRule rule, String subject) {
            who.add(rule.name() + ":" + subject);
            long count = counts.merge(rule.key(subject, NOW), 1L, Long::sum);
            return Mono.just(rule.decide(count, NOW));
        }
    }

    private final MemoryLimiter limiter = new MemoryLimiter();
    private final RateLimitFilter filter = new RateLimitFilter(RateRules.standard(5, 30, 20), limiter, CLOCK, false);
    private final RateLimitFilter behindProxy = new RateLimitFilter(RateRules.standard(5, 30, 20), limiter, CLOCK, true);

    private MockServerWebExchange patientExchange(MockServerHttpRequest request, String patientId) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        exchange.getAttributes().put(GatewayGuardFilter.CALLER, new Caller("user-" + patientId, "PATIENT", patientId));
        return exchange;
    }

    private MockServerWebExchange refill(String patientId) {
        return patientExchange(MockServerHttpRequest.post("/api/v1/fills/refill-requests").build(), patientId);
    }

    @Test
    void theSixthRefillRequestInAnHourGets429WithRetryAfter() {
        for (int i = 1; i <= 5; i++) {
            FilterTestSupport support = new FilterTestSupport();
            filter.filter(refill("pat-1"), support.chain).block();
            assertTrue(support.reachedTheService(), "request " + i);
        }
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange sixth = refill("pat-1");
        filter.filter(sixth, support.chain).block();

        assertFalse(support.reachedTheService());
        assertEquals(429, sixth.getResponse().getStatusCode().value());
        assertEquals("3600", sixth.getResponse().getHeaders().getFirst("Retry-After"));
        assertTrue(sixth.getResponse().getBodyAsString().block().contains("\"status\":429"));
    }

    @Test
    void anotherPatientHasHisOwnCount() {
        for (int i = 1; i <= 6; i++) {
            filter.filter(refill("pat-1"), new FilterTestSupport().chain).block();
        }
        FilterTestSupport support = new FilterTestSupport();
        filter.filter(refill("pat-2"), support.chain).block();
        assertTrue(support.reachedTheService());
    }

    @Test
    void the31stSearchInAMinuteGets429() {
        for (int i = 1; i <= 30; i++) {
            FilterTestSupport support = new FilterTestSupport();
            filter.filter(patientExchange(MockServerHttpRequest.get("/api/v1/search/pharmacies").build(), "pat-1"), support.chain).block();
            assertTrue(support.reachedTheService(), "search " + i);
        }
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange last = patientExchange(MockServerHttpRequest.get("/api/v1/search/pharmacies").build(), "pat-1");
        filter.filter(last, support.chain).block();
        assertEquals(429, last.getResponse().getStatusCode().value());
        assertFalse(support.reachedTheService());
    }

    @Test
    void callsWithoutALimitAreNotCounted() {
        FilterTestSupport support = new FilterTestSupport();
        filter.filter(patientExchange(MockServerHttpRequest.get("/api/v1/patients/me").build(), "pat-1"), support.chain).block();
        assertTrue(support.reachedTheService());
        assertTrue(limiter.who.isEmpty());
    }

    @Test
    void loginsAreCountedPerAddress() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("203.0.113.7", 5555)).build());
        filter.filter(exchange, new FilterTestSupport().chain).block();
        assertEquals(List.of("login:203.0.113.7"), limiter.who);
    }

    @Test
    void forwardedAddressIsIgnoredWhenNotTrusted() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login")
                .header("X-Forwarded-For", "198.51.100.1")
                .remoteAddress(new InetSocketAddress("203.0.113.7", 5555)).build());
        filter.filter(exchange, new FilterTestSupport().chain).block();
        assertEquals(List.of("login:203.0.113.7"), limiter.who);
    }

    @Test
    void forwardedAddressIsUsedBehindAProxy() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login")
                .header("X-Forwarded-For", "198.51.100.1")
                .remoteAddress(new InetSocketAddress("172.18.0.9", 5555)).build());
        behindProxy.filter(exchange, new FilterTestSupport().chain).block();
        assertEquals(List.of("login:198.51.100.1"), limiter.who);
    }
}
