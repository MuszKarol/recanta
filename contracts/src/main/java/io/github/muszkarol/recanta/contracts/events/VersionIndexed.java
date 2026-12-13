package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;

public record VersionIndexed(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        List<String> chunkIds,
        String embeddingModel,
        Instant indexedAt) {

    public VersionIndexed {
        chunkIds = List.copyOf(chunkIds);
    }
}
