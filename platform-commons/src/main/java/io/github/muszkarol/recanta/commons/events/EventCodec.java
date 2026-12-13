package io.github.muszkarol.recanta.commons.events;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

/** JSON encoding of {@link EventEnvelope} used on Kafka in the MVP (see ADR 0007). */
public class EventCodec {

    private final JsonMapper mapper;

    public EventCodec(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public String encode(EventEnvelope<?> envelope) {
        return mapper.writeValueAsString(envelope);
    }

    public <T> EventEnvelope<T> decode(String json, Class<T> payloadType) {
        JavaType type = mapper.getTypeFactory().constructParametricType(EventEnvelope.class, payloadType);
        return mapper.readValue(json, type);
    }
}
