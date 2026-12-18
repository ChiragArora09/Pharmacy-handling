package com.health.apigateway.rules;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class CorrelationIdsTest {

    @Test
    void aPlainIdFromTheCallerIsKept() {
        assertEquals("demo-refill-001", CorrelationIds.accept("demo-refill-001"));
        String uuid = UUID.randomUUID().toString();
        assertEquals(uuid, CorrelationIds.accept(uuid));
    }

    @Test
    void aMissingIdIsMadeUp() {
        String made = CorrelationIds.accept(null);
        assertEquals(36, made.length());
        assertNotEquals(made, CorrelationIds.accept(null));
        assertEquals(36, CorrelationIds.accept("").length());
    }

    @Test
    void anUnsafeIdIsReplaced() {
        assertNotEquals("short", CorrelationIds.accept("short"));
        assertNotEquals("has space in it", CorrelationIds.accept("has space in it"));
        String lineBreak = "abcdefgh\nINFO fake log line";
        assertNotEquals(lineBreak, CorrelationIds.accept(lineBreak));
        String tooLong = "a".repeat(65);
        assertNotEquals(tooLong, CorrelationIds.accept(tooLong));
        assertEquals(36, CorrelationIds.accept(tooLong).length());
    }
}
