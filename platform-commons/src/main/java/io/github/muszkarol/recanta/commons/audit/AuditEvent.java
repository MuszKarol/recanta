package io.github.muszkarol.recanta.commons.audit;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A human or system action kept as evidence.
 *
 * @param actorType USER, AGENT or SYSTEM
 * @param decision ALLOW, DENY or a domain outcome such as APPROVED
 */
public record AuditEvent(
        Instant occurredAt,
        String tenantId,
        String actorType,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        @Nullable String decision,
        @Nullable String traceId,
        Map<String, String> attributes) {

    public AuditEvent {
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(action, "action");
        attributes = Map.copyOf(attributes);
    }
}
