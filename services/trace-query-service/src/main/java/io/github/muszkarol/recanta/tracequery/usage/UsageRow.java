package io.github.muszkarol.recanta.tracequery.usage;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** One row of the usage trace as usage-trace-service chained it. */
public record UsageRow(
        String tenantId,
        String eventId,
        Instant occurredAt,
        String type,
        String requestId,
        @Nullable String traceId,
        String subjectId,
        @Nullable String actorId,
        @Nullable String clientId,
        @Nullable String purpose,
        String channel,
        String toolName,
        @Nullable String grantId,
        String queryHash,
        @Nullable String spaceId,
        @Nullable String documentId,
        @Nullable String versionId,
        @Nullable String chunkId,
        @Nullable Integer classification,
        @Nullable Integer rank,
        @Nullable Float score,
        @Nullable String denialReason) {}
