package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Containment signal: consumers mark versions and chunks as RECALLED and drop them from caches. */
public record KnowledgeRecalled(
        String tenantId,
        String recallId,
        RecallType type,
        Severity severity,
        List<String> documentIds,
        List<String> versionIds,
        List<String> chunkIds,
        @Nullable String replacementVersionId,
        boolean freezeSpaces,
        List<String> spaceIds,
        String reason,
        Instant recalledAt) {

    public KnowledgeRecalled {
        documentIds = List.copyOf(documentIds);
        versionIds = List.copyOf(versionIds);
        chunkIds = List.copyOf(chunkIds);
        spaceIds = List.copyOf(spaceIds);
    }
}
