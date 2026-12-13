package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Entry of the agent revocation list; the JSON shape matches the example in the design. */
public record RevocationIssued(
        String tenantId,
        String revocationId,
        String recallId,
        String agentId,
        RecallType type,
        Severity severity,
        String documentId,
        List<String> versionIds,
        List<String> chunkIds,
        @Nullable String replacementVersionId,
        Instant issuedAt,
        Instant ackDeadline) {

    public RevocationIssued {
        versionIds = List.copyOf(versionIds);
        chunkIds = List.copyOf(chunkIds);
    }
}
