package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record VersionIndexed(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        List<String> chunkIds,
        String embeddingModel,
        Instant indexedAt,
        Map<String, List<String>> subjectTokensByChunk) {

    public VersionIndexed {
        chunkIds = List.copyOf(chunkIds);
        subjectTokensByChunk = Map.copyOf(subjectTokensByChunk);
    }
}
