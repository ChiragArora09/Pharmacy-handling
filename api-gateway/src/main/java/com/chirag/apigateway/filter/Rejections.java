package com.chirag.apigateway.filter;

import com.chirag.apigateway.rules.ErrorJson;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Clock;

// Ends a request at the gateway with a JSON error answer.
final class Rejections {

    private Rejections() {
    }

    static Mono<Void> reject(ServerWebExchange exchange, Clock clock, int status, String error, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatusCode.valueOf(status));
        response.getHeaders().set(HttpHeaders.CONTENT_TYPE, "application/json");
        String path = exchange.getRequest().getURI().getPath();
        byte[] bytes = ErrorJson.body(clock.instant(), status, error, message, path).getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }
}
