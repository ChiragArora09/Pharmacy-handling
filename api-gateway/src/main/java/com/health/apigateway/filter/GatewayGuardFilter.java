package com.health.apigateway.filter;

import com.health.apigateway.rules.GatewayPaths;
import com.health.apigateway.rules.TokenCheck;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Clock;

// Second filter: the door. In this order:
//   1. a path that tries tricks (../, %2e) is refused (400);
//   2. /internal/... is never reachable here (404, the same answer as for a path that does not exist);
//   3. login, register and the health check go through without a token;
//   4. everything else needs a valid login token (401), and the operator paths need the ADMIN login (403).
// A valid caller is remembered for the rate limit filter. The token itself goes on to the service unchanged,
// and the service checks it again.
@Component
public class GatewayGuardFilter implements GlobalFilter, Ordered {

    public static final String CALLER = "gateway.caller";

    private final TokenCheck tokenCheck;
    private final Clock clock;

    public GatewayGuardFilter(TokenCheck tokenCheck, Clock clock) {
        this.tokenCheck = tokenCheck;
        this.clock = clock;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var request = exchange.getRequest();
        String method = request.getMethod().name();
        String path = request.getURI().getPath();

        if (GatewayPaths.isSuspicious(request.getURI().getRawPath())) {
            return Rejections.reject(exchange, clock, 400, "Bad Request", "This address is not allowed.");
        }
        if (GatewayPaths.isInternal(path)) {
            return Rejections.reject(exchange, clock, 404, "Not Found", "No such address.");
        }
        // The browser's permission check before a real call carries no token. The CORS rules answer it.
        if ("OPTIONS".equalsIgnoreCase(method) || GatewayPaths.isPublic(method, path)) {
            return chain.filter(exchange);
        }

        TokenCheck.Result result = tokenCheck.check(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        if (!result.ok()) {
            exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            return Rejections.reject(exchange, clock, 401, "Unauthorized", "Log in to continue.");
        }
        if (GatewayPaths.isOperatorOnly(path) && !result.caller().isAdmin()) {
            return Rejections.reject(exchange, clock, 403, "Forbidden", "You are not allowed to do this.");
        }
        exchange.getAttributes().put(CALLER, result.caller());
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return -200;
    }
}
