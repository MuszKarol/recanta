package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.Channel;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import io.github.muszkarol.recanta.contracts.model.UsedChunk;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class TraceFixtures {

    public static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");
    public static final Caller ANNA = new Caller("acme", "anna", "support-bot", "support-bot", "customer-support",
            "sid", "jti", List.of("knowledge:search"));

    private TraceFixtures() {}

    public static KnowledgeUsageEvent retrieved(String eventId, String requestId, String... chunkIds) {
        return retrieved(ANNA, eventId, requestId, chunkIds);
    }

    public static KnowledgeUsageEvent retrieved(Caller caller, String eventId, String requestId, String... chunkIds) {
        List<UsedChunk> chunks = new ArrayList<>();
        for (int i = 0; i < chunkIds.length; i++) {
            chunks.add(new UsedChunk("spc_1", "doc_1", "ver_1", chunkIds[i], 1, i + 1, 0.5f));
        }
        return new KnowledgeUsageEvent(eventId, NOW, UsageType.RETRIEVED, requestId, "trace-1", Channel.MCP,
                "search_knowledge", "grt_1", "a".repeat(64), caller, chunks, null);
    }
}
