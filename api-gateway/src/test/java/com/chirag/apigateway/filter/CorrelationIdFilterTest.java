package com.chirag.apigateway.filter;

import com.chirag.apigateway.rules.CorrelationIds;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void aMadeUpIdGoesToTheServiceAndBackToTheCaller() {
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/patients/me").build());

        filter.filter(exchange, support.chain).block();

        String toService = support.passedOn.get().getRequest().getHeaders().getFirst(CorrelationIds.HEADER);
        String toCaller = exchange.getResponse().getHeaders().getFirst(CorrelationIds.HEADER);
        assertNotNull(toService);
        assertEquals(36, toService.length());
        assertEquals(toService, toCaller);
    }

    @Test
    void aPlainIdFromTheCallerIsKept() {
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/fills/refill-requests").header(CorrelationIds.HEADER, "demo-refill-001").build());

        filter.filter(exchange, support.chain).block();

        assertEquals("demo-refill-001", support.passedOn.get().getRequest().getHeaders().getFirst(CorrelationIds.HEADER));
        assertEquals("demo-refill-001", exchange.getResponse().getHeaders().getFirst(CorrelationIds.HEADER));
    }

    @Test
    void anUnsafeIdIsReplacedBeforeItReachesTheLogs() {
        FilterTestSupport support = new FilterTestSupport();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/patients/me").header(CorrelationIds.HEADER, "x y").build());

        filter.filter(exchange, support.chain).block();

        assertEquals(36, support.passedOn.get().getRequest().getHeaders().getFirst(CorrelationIds.HEADER).length());
    }
}
