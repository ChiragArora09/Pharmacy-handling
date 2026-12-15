package com.chirag.apigateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

// A fake "rest of the gateway": it records the request that reached it, so a test can see what was passed on.
final class FilterTestSupport {

    final AtomicReference<org.springframework.web.server.ServerWebExchange> passedOn = new AtomicReference<>();

    final GatewayFilterChain chain = exchange -> {
        passedOn.set(exchange);
        return Mono.empty();
    };

    boolean reachedTheService() {
        return passedOn.get() != null;
    }

    static MockServerWebExchange exchange(MockServerHttpRequest request) {
        return MockServerWebExchange.from(request);
    }
}
