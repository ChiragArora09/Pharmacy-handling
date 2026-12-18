package com.health.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();
    private final HttpServletRequest request = mock(HttpServletRequest.class);
    private final HttpServletResponse response = mock(HttpServletResponse.class);

    @Test
    void theIdFromTheGatewayIsInTheLogContextWhileTheRequestRuns_andGoneAfter() throws Exception {
        when(request.getHeader("X-Correlation-Id")).thenReturn("gw-req-0001");
        AtomicReference<String> seenInside = new AtomicReference<>();
        FilterChain chain = (req, res) -> seenInside.set(MDC.get("correlationId"));

        filter.doFilter(request, response, chain);

        assertThat(seenInside.get()).isEqualTo("gw-req-0001");
        assertThat(MDC.get("correlationId")).isNull();
        verify(response).setHeader("X-Correlation-Id", "gw-req-0001");
    }

    @Test
    void aCallWithoutAnIdGetsANewOne() throws Exception {
        AtomicReference<String> seenInside = new AtomicReference<>();
        FilterChain chain = (req, res) -> seenInside.set(MDC.get("correlationId"));

        filter.doFilter(request, response, chain);

        assertThat(seenInside.get()).hasSize(36);
    }

    @Test
    void anUnsafeIdIsReplaced() {
        assertThat(CorrelationIdFilter.accept("bad\nINFO fake")).hasSize(36);
        assertThat(CorrelationIdFilter.accept("short")).hasSize(36);
        assertThat(CorrelationIdFilter.accept("a".repeat(65))).hasSize(36);
        assertThat(CorrelationIdFilter.accept("ok-id-12345")).isEqualTo("ok-id-12345");
    }

    @Test
    void theIdIsRemovedEvenWhenTheRequestFails() {
        FilterChain chain = (req, res) -> {
            throw new IllegalStateException("boom");
        };
        try {
            filter.doFilter(request, response, chain);
        } catch (Exception expected) {
            // the request failed on purpose
        }
        assertThat(MDC.get("correlationId")).isNull();
    }
}
