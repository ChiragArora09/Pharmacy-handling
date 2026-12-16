package com.chirag.apigateway.filter;

import com.chirag.apigateway.rules.Caller;
import com.chirag.apigateway.rules.ClientAddress;
import com.chirag.apigateway.rules.RateRule;
import com.chirag.apigateway.rules.RateRules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Clock;

// Third filter: too many calls get a 429 and a Retry-After header. The limits are in RateRules.
// Searches and refill requests are counted per patient (from the token). Logins are counted per address,
// because nobody is logged in yet.
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private final RateRules rules;
    private final RateLimiter limiter;
    private final Clock clock;
    private final boolean trustForwardedFor;

    public RateLimitFilter(RateRules rules, RateLimiter limiter, Clock clock,
                           @Value("${app.gateway.trust-forwarded-for:false}") boolean trustForwardedFor) {
        this.rules = rules;
        this.limiter = limiter;
        this.clock = clock;
        this.trustForwardedFor = trustForwardedFor;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getURI().getPath();

        var rule = rules.match(method, path);
        if (rule.isEmpty()) {
            return chain.filter(exchange);
        }
        String who = whoIsCounted(exchange, rule.get(), trustForwardedFor);
        return limiter.hit(rule.get(), who).flatMap(decision -> {
            if (decision.allowed()) {
                return chain.filter(exchange);
            }
            exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
            return Rejections.reject(exchange, clock, 429, "Too Many Requests",
                    "Too many requests. Try again in " + decision.retryAfterSeconds() + " seconds.");
        });
    }

    private static String whoIsCounted(ServerWebExchange exchange, RateRule rule, boolean trustForwardedFor) {
        Caller caller = exchange.getAttribute(GatewayGuardFilter.CALLER);
        if (rule.subject() == RateRule.Subject.USER && caller != null) {
            return caller.rateKey();
        }
        var address = exchange.getRequest().getRemoteAddress();
        String connection = address == null || address.getAddress() == null ? null : address.getAddress().getHostAddress();
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        return ClientAddress.of(forwarded, connection, trustForwardedFor);
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
