package io.github.muszkarol.recanta.catalog.domain;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.time.Instant;
import java.util.Objects;

public record KnowledgeSpace(
        String id,
        String tenantId,
        String name,
        String ownerId,
        Classification defaultClassification,
        String anonymizationProfile,
        String chunkingStrategy,
        String embeddingModel,
        int retentionDays,
        ReviewPolicy reviewPolicy,
        boolean frozen,
        Instant createdAt) {

    public KnowledgeSpace {
        Objects.requireNonNull(id);
        Objects.requireNonNull(tenantId);
        Objects.requireNonNull(name);
        Objects.requireNonNull(reviewPolicy);
        if (retentionDays < 1) {
            throw new IllegalArgumentException("retentionDays must be positive");
        }
    }

    public KnowledgeSpace withFrozen(boolean value) {
        return new KnowledgeSpace(id, tenantId, name, ownerId, defaultClassification, anonymizationProfile,
                chunkingStrategy, embeddingModel, retentionDays, reviewPolicy, value, createdAt);
    }
}
