package io.github.muszkarol.recanta.indexing.index;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record IndexedChunk(
        String chunkId,
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        int position,
        int classification,
        PointStatus status,
        String anonymization,
        String embeddingModel,
        @Nullable String lang,
        String title,
        String content,
        int tokenCount,
        float[] embedding,
        Instant indexedAt) {}
