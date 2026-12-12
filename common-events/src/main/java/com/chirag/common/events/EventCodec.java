package com.chirag.common.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;

// Turns an event into JSON text and back. Events travel as plain text, so Kafka needs only string serializers.
// All dates inside payloads are text, so no extra Jackson module is needed.
public class EventCodec {

    private final ObjectMapper mapper = new ObjectMapper()
            // A newer producer may add a field. An older consumer ignores it.
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public String toJson(EventEnvelope<?> event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The event could not be written as JSON: " + e.getMessage(), e);
        }
    }

    // Throws NonRetryableEventException for text that is not a complete event of this kind.
    public <T> EventEnvelope<T> fromJson(String json, Class<T> payloadType) {
        if (json == null || json.isBlank()) {
            throw new NonRetryableEventException("The event is empty");
        }
        EventEnvelope<T> event;
        try {
            JavaType type = mapper.getTypeFactory().constructParametricType(EventEnvelope.class, payloadType);
            event = mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new NonRetryableEventException("The event is not valid JSON of the expected shape: " + e.getOriginalMessage(), e);
        }
        if (event == null || event.eventId() == null || event.payload() == null) {
            throw new NonRetryableEventException("The event has no eventId or no payload");
        }
        return event;
    }
}
