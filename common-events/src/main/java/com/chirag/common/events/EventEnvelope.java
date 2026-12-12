package com.chirag.common.events;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

// The wrapper around every event.
//
//   eventId           unique. A consumer that sees the same id twice does the work once.
//   eventType         what the payload is, for example "fill.status-changed".
//   eventVersion      the version of the payload format (1 for now).
//   occurredAt        when it happened, as text in UTC (2026-12-03T09:15:00Z).
//   aggregateVersion  the version of the thing that changed (the fill, the stock row). A consumer that already holds
//                     a newer version ignores the event. 0 when the thing has no version.
//   correlationId     one id that follows a request through every service and log.
//   payload           the details the consumers need.
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int eventVersion,
        String occurredAt,
        long aggregateVersion,
        String correlationId,
        T payload
) {

    public static final int CURRENT_VERSION = 1;

    public static <T> EventEnvelope<T> of(String eventType, long aggregateVersion, T payload, Clock clock) {
        return new EventEnvelope<>(UUID.randomUUID(), eventType, CURRENT_VERSION, Instant.now(clock).toString(),
                aggregateVersion, Correlation.current(), payload);
    }
}
