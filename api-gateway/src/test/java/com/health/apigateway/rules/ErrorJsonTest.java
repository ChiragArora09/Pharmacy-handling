package com.health.apigateway.rules;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ErrorJsonTest {

    @Test
    void hasTheSameFiveFieldsAsTheServices() {
        String json = ErrorJson.body(Instant.parse("2026-12-13T10:00:00Z"), 429, "Too Many Requests",
                "Try again in 30 seconds.", "/api/v1/search/pharmacies");
        assertEquals("{\"timestamp\":\"2026-12-13T10:00:00Z\",\"status\":429,\"error\":\"Too Many Requests\","
                + "\"message\":\"Try again in 30 seconds.\",\"path\":\"/api/v1/search/pharmacies\"}", json);
    }

    @Test
    void quotesAndLineBreaksInThePathCannotBreakTheJson() {
        String json = ErrorJson.body(Instant.EPOCH, 400, "Bad Request", "x", "/a\"b\\c\nd");
        assertEquals("{\"timestamp\":\"1970-01-01T00:00:00Z\",\"status\":400,\"error\":\"Bad Request\","
                + "\"message\":\"x\",\"path\":\"/a\\\"b\\\\c\\nd\"}", json);
    }
}
