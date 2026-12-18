package com.health.apigateway.filter;

import com.health.apigateway.rules.CorrelationIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

// First filter. Gives every request one correlation id, passes it on to the service in the X-Correlation-Id header,
// returns it to the caller in the answer, and writes one log line when the request is done.
// To follow one refill request, take the id from the answer header and search the logs of every service for it.
@Component
public class CorrelationIdFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(CorrelationIdFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String id = CorrelationIds.accept(exchange.getRequest().getHeaders().getFirst(CorrelationIds.HEADER));

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set(CorrelationIds.HEADER, id))
                .build();
        exchange.getResponse().getHeaders().set(CorrelationIds.HEADER, id);

        String method = request.getMethod().name();
        String path = request.getURI().getPath();
        return chain.filter(exchange.mutate().request(request).build())
                .then(Mono.fromRunnable(() -> {
                    var status = exchange.getResponse().getStatusCode();
                    // Only the method, path and status: no query text (it can hold a place or a medicine) and no token.
                    log.info("{} {} -> {} [correlationId={}]", method, path, status == null ? 200 : status.value(), id);
                }));
    }

    @Override
    public int getOrder() {
        return -300;
    }
}
