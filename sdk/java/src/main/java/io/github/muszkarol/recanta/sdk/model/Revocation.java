package io.github.muszkarol.recanta.sdk.model;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Knowledge the agent must remove from its caches, memory and own indexes, then acknowledge before the
 * deadline. A missed deadline suspends the agent's grants.
 */
public record Revocation(
        String revocationId,
        String recallId,
        String agentId,
        String type,
        String severity,
        String documentId,
        List<String> versionIds,
        List<String> chunkIds,
        @Nullable String replacementVersionId,
        Instant issuedAt,
        Instant ackDeadline,
        String status,
        @Nullable Instant ackedAt,
        @Nullable Integer removedCount) {

    public Revocation {
        versionIds = versionIds == null ? List.of() : List.copyOf(versionIds);
        chunkIds = chunkIds == null ? List.of() : List.copyOf(chunkIds);
    }

    public boolean acknowledged() {
        return "ACKED".equals(status);
    }
}
