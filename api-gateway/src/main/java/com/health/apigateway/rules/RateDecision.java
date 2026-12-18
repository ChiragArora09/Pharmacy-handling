package com.health.apigateway.rules;

// The answer of a rate limit check: may this call go on, how many calls were counted, and when to try again.
public record RateDecision(boolean allowed, long count, int limit, long retryAfterSeconds) {

    // Used when Redis cannot be reached: the call goes on (the services have their own checks), nothing is counted.
    public static RateDecision unchecked() {
        return new RateDecision(true, 0, 0, 0);
    }
}
