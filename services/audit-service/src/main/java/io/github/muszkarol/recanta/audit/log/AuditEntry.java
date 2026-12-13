package io.github.muszkarol.recanta.audit.log;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/** One action as the service that performed it reported it. */
public record AuditEntry(
        String tenantId,
        String eventId,
        Instant occurredAt,
        String service,
        String actorType,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        @Nullable String decision,
        @Nullable String traceId,
        Map<String, String> attributes) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public AuditEntry {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(eventId, "eventId");
        attributes = Map.copyOf(attributes);
    }

    /** A JSON array, so no value can shift into its neighbour without changing the hash. */
    public String canonical() {
        List<Object> fields = new ArrayList<>(Arrays.asList(tenantId, eventId, occurredAt.toEpochMilli(), service,
                actorType, actorId, action, resourceType, resourceId, decision, traceId));
        fields.add(new TreeMap<>(attributes));
        return JSON.writeValueAsString(fields);
    }
}
