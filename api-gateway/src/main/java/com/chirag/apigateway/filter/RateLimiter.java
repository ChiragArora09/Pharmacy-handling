package com.chirag.apigateway.filter;

import com.chirag.apigateway.rules.RateDecision;
import com.chirag.apigateway.rules.RateRule;
import reactor.core.publisher.Mono;

// Counts one call against a rule for one person (or address) and says whether it may go on.
public interface RateLimiter {

    Mono<RateDecision> hit(RateRule rule, String who);
}
