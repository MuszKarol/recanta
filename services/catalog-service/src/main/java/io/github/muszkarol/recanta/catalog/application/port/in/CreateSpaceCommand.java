package io.github.muszkarol.recanta.catalog.application.port.in;

import io.github.muszkarol.recanta.commons.context.Classification;
import org.jspecify.annotations.Nullable;

public record CreateSpaceCommand(
        String name,
        Classification defaultClassification,
        @Nullable String anonymizationProfile,
        @Nullable String chunkingStrategy,
        @Nullable String embeddingModel,
        int retentionDays,
        boolean reviewRequired,
        Classification autoApproveMax) {}
