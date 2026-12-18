package com.health.apigateway.config;

import com.health.apigateway.filter.RateLimiter;
import com.health.apigateway.filter.RedisRateLimiter;
import com.health.apigateway.rules.RateRules;
import com.health.apigateway.rules.TokenCheck;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

import java.time.Clock;

@Configuration
public class GatewayConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    TokenCheck tokenCheck(
            @Value("${app.security.jwt.secret:}") String secret,
            @Value("${app.security.jwt.issuer:prescription-refill-system}") String issuer) {
        return TokenCheck.forSecret(secret, issuer);
    }

    @Bean
    RateRules rateRules(
            @Value("${app.gateway.limits.refills-per-hour:5}") int refillsPerHour,
            @Value("${app.gateway.limits.searches-per-minute:30}") int searchesPerMinute,
            @Value("${app.gateway.limits.logins-per-minute:20}") int loginsPerMinute) {
        return RateRules.standard(refillsPerHour, searchesPerMinute, loginsPerMinute);
    }

    @Bean
    RateLimiter rateLimiter(ReactiveStringRedisTemplate redis, Clock clock) {
        return new RedisRateLimiter(redis, clock);
    }
}
