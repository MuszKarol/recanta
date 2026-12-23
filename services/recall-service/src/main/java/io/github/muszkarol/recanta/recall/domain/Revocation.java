package io.github.muszkarol.recanta.recall.domain;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Entry of the agent revocation list: one per agent and recalled document. */
public record Revocation(
        String revocationId,
        String tenantId,
        String recallId,
        String agentId,
        RecallType type,
        Severity severity,
        String documentId,
        List<String> versionIds,
        List<String> chunkIds,
        @Nullable String replacementVersionId,
        Instant issuedAt,
        Instant ackDeadline,
        RevocationStatus status,
        @Nullable Instant ackedAt,
        @Nullable Integer removedCount) {

    public Revocation {
        versionIds = List.copyOf(versionIds);
        chunkIds = List.copyOf(chunkIds);
    }

    public Revocation acked(int removed, Instant now) {
        return new Revocation(revocationId, tenantId, recallId, agentId, type, severity, documentId, versionIds,
                chunkIds, replacementVersionId, issuedAt, ackDeadline, RevocationStatus.ACKED, now, removed);
    }

    public Revocation overdue() {
        return new Revocation(revocationId, tenantId, recallId, agentId, type, severity, documentId, versionIds,
                chunkIds, replacementVersionId, issuedAt, ackDeadline, RevocationStatus.OVERDUE, null, null);
    }
}
