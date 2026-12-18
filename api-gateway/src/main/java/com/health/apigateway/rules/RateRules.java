package com.health.apigateway.rules;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

// The limits that apply at the gateway.
public final class RateRules {

    private final List<RateRule> rules;

    public RateRules(List<RateRule> rules) {
        this.rules = List.copyOf(rules);
    }

    // The three limits of this project: refill requests and searches per patient, and logins per address.
    public static RateRules standard(int refillsPerHour, int searchesPerMinute, int loginsPerMinute) {
        return new RateRules(List.of(
                new RateRule("refill", "POST", "/api/v1/fills/refill-requests", refillsPerHour, Duration.ofHours(1), RateRule.Subject.USER),
                new RateRule("search", "GET", "/api/v1/search", searchesPerMinute, Duration.ofMinutes(1), RateRule.Subject.USER),
                new RateRule("login", "POST", "/api/v1/auth/login", loginsPerMinute, Duration.ofMinutes(1), RateRule.Subject.IP)));
    }

    public Optional<RateRule> match(String method, String path) {
        return rules.stream().filter(r -> r.matches(method, path)).findFirst();
    }
}
