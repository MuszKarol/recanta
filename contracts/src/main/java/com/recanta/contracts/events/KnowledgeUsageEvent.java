package com.recanta.contracts.events;

import com.recanta.contracts.model.Caller;
import com.recanta.contracts.model.Channel;
import com.recanta.contracts.model.UsageType;
import com.recanta.contracts.model.UsedChunk;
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
