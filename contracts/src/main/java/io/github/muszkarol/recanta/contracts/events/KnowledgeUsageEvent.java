package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.Channel;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import io.github.muszkarol.recanta.contracts.model.UsedChunk;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** One retrieval, citation or denial; denials carry a reason code and no chunks. */
public record KnowledgeUsageEvent(
        String eventId,
        Instant occurredAt,
        UsageType type,
        String requestId,
        @Nullable String traceId,
        Channel channel,
        String toolName,
        @Nullable String grantId,
        String queryHash,
        Caller caller,
        List<UsedChunk> chunks,
        @Nullable String denialReason) {

    public KnowledgeUsageEvent {
        chunks = List.copyOf(chunks);
    }
}
