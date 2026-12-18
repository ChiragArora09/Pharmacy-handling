package com.health.common.events;

import org.slf4j.MDC;

import java.util.UUID;

// The correlation id of the work in progress. The gateway (Step 7) puts it in the log context for each request.
// Until then, and for background work such as the daily scan, a new one is made.
public final class Correlation {

    public static final String MDC_KEY = "correlationId";

    public static String current() {
        String id = MDC.get(MDC_KEY);
        return id == null || id.isBlank() ? UUID.randomUUID().toString() : id;
    }

    private Correlation() {
    }
}
