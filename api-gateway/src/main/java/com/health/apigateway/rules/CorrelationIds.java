package com.health.apigateway.rules;

import java.util.UUID;
import java.util.regex.Pattern;

// The correlation id is one id for one request, written in every log line and event it causes.
// A caller may send its own (handy when testing), but only a plain one: 8 to 64 letters, digits, dot, dash or underscore.
// Anything else (spaces, line breaks, very long text) is replaced, so nobody can write fake lines into the logs.
public final class CorrelationIds {

    public static final String HEADER = "X-Correlation-Id";

    private static final Pattern PLAIN = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    private CorrelationIds() {
    }

    public static String accept(String incoming) {
        if (incoming != null && PLAIN.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }
}
