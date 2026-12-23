package io.github.muszkarol.recanta.ledger.retrieval;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A chunk an agent retrieved, or a retrieval without chunks; enough to check an answer report against. */
public record Retrieval(
        String tenantId,
        String requestId,
        String subjectId,
        String agentId,
        @Nullable String chunkId,
        Instant retrievedAt) {}
