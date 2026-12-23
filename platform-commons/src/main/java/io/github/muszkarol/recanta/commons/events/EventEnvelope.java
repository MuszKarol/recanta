package io.github.muszkarol.recanta.commons.events;

import io.github.muszkarol.recanta.commons.context.Ids;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Metadata wrapped around every integration event; the tenant is the Kafka key to keep per-tenant order. */
public record EventEnvelope<T>(
        String eventId,
        String type,
        Instant occurredAt,
        String tenantId,
        @Nullable String traceId,
        T payload) {

    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(payload, "payload");
    }

    public static <T> EventEnvelope<T> of(String type, String tenantId, @Nullable String traceId, T payload, Instant at) {
        return new EventEnvelope<>(Ids.newId("evt", at), type, at, tenantId, traceId, payload);
    }
}
