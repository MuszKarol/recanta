package io.github.muszkarol.recanta.trace.chain;

import java.time.Instant;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** One trace row: a retrieved or cited chunk, or a request without chunks (denial or empty result). */
public record UsageRecord(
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
        @Nullable String denialReason) {

    /** The agent identity, resolved like {@code CallerContext.agentId()}. */
    public String agentId() {
        if (actorId != null) {
            return actorId;
        }
        return clientId != null ? clientId : subjectId;
    }

    /** Stable text form covered by the hash; field order is part of the format. */
    public String canonical() {
        return Stream.of(tenantId, eventId, occurredAt.toEpochMilli(), type, requestId, traceId, subjectId, actorId,
                        clientId, purpose, channel, toolName, grantId, queryHash, spaceId, documentId, versionId,
                        chunkId, classification, rank, score, denialReason)
                .map(v -> Objects.toString(v, ""))
                .collect(Collectors.joining("|"));
    }
}
