package com.health.common.security;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

// Puts the correlation id of the request into the log context, so every log line of this request can show it,
// and so events written while handling the request carry it. The id comes from the gateway in the
// X-Correlation-Id header. A call that did not come through the gateway (Swagger, another service) gets a new id.
// The id is also returned in the answer.
public class CorrelationIdFilter implements Filter {

    public static final String HEADER = "X-Correlation-Id";
    // Same key as Correlation.MDC_KEY in common-events (this module does not depend on that one).
    public static final String MDC_KEY = "correlationId";

    // A plain id only: 8 to 64 letters, digits, dot, dash or underscore. Anything else is replaced.
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    static String accept(String incoming) {
        return incoming != null && PLAIN.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String id = accept(((HttpServletRequest) request).getHeader(HEADER));
        MDC.put(MDC_KEY, id);
        ((HttpServletResponse) response).setHeader(HEADER, id);
        try {
            chain.doFilter(request, response);
        } finally {
            // The thread goes back to the pool: the next request must not inherit this id.
            MDC.remove(MDC_KEY);
        }
    }
}
