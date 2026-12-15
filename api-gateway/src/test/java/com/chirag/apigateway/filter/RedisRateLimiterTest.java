package com.chirag.apigateway.filter;

import com.chirag.apigateway.rules.RateDecision;
import com.chirag.apigateway.rules.RateRule;
import com.chirag.apigateway.rules.RateRules;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class RedisRateLimiterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(1_800_000_000L), ZoneOffset.UTC);

    private final ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
    private final ReactiveValueOperations<String, String> ops = mock(ReactiveValueOperations.class);
    private final RedisRateLimiter limiter = new RedisRateLimiter(redis, CLOCK);
    private final RateRule search = RateRules.standard(5, 30, 20).match("GET", "/api/v1/search/pharmacies").orElseThrow();

    RedisRateLimiterTest() {
        when(redis.opsForValue()).thenReturn(ops);
    }

    @Test
    void theFirstCallOfAWindowSetsAnExpiry() {
        when(ops.increment("rl:search:pat-1:30000000")).thenReturn(Mono.just(1L));
        when(redis.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        RateDecision decision = limiter.hit(search, "pat-1").block();

        assertTrue(decision.allowed());
        assertEquals(1, decision.count());
        verify(redis).expire("rl:search:pat-1:30000000", Duration.ofSeconds(65));
    }

    @Test
    void laterCallsDoNotResetTheExpiry() {
        when(ops.increment("rl:search:pat-1:30000000")).thenReturn(Mono.just(31L));

        RateDecision decision = limiter.hit(search, "pat-1").block();

        assertFalse(decision.allowed());
        assertEquals(60, decision.retryAfterSeconds());
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    void whenRedisFailsTheCallGoesOn() {
        when(ops.increment(anyString())).thenReturn(Mono.error(new IllegalStateException("Redis is down")));

        RateDecision decision = limiter.hit(search, "pat-1").block();

        assertTrue(decision.allowed());
        assertEquals(0, decision.count());
    }
}
