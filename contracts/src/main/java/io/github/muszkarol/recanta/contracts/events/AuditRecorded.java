package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** A human or system action, sent by the service that performed it to audit-service. */
public record AuditRecorded(
        String tenantId,
        String service,
        String actorType,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        @Nullable String decision,
        @Nullable String traceId,
        Map<String, String> attributes,
        Instant occurredAt) {}
