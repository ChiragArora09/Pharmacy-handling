package com.chirag.apigateway.filter;

import com.chirag.apigateway.rules.RateDecision;
import com.chirag.apigateway.rules.RateRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;

// Keeps the counts in Redis: INCR on the key of this window, and an expiry set on the first call so old keys go away.
// If Redis is slow or down, the call goes on (and a warning is logged): a broken counter must not stop the whole app.
// The services still protect themselves (one open fill per prescription is a database rule, not a counter).
public class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);
    private static final Duration REDIS_WAIT = Duration.ofMillis(500);

    private final ReactiveStringRedisTemplate redis;
    private final Clock clock;

    public RedisRateLimiter(ReactiveStringRedisTemplate redis, Clock clock) {
        this.redis = redis;
        this.clock = clock;
    }

    @Override
    public Mono<RateDecision> hit(RateRule rule, String who) {
        long now = clock.instant().getEpochSecond();
        String key = rule.key(who, now);
        return redis.opsForValue().increment(key)
                .flatMap(count -> count == 1
                        ? redis.expire(key, rule.window().plusSeconds(5)).thenReturn(count)
                        : Mono.just(count))
                .map(count -> rule.decide(count, now))
                .timeout(REDIS_WAIT)
                .onErrorResume(ex -> {
                    log.warn("Rate limit '{}' not checked, Redis did not answer: {}", rule.name(), ex.toString());
                    return Mono.just(RateDecision.unchecked());
                });
    }
}
