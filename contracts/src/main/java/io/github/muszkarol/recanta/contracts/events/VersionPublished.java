package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record VersionPublished(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        @Nullable String previousVersionId,
        int classification,
        Instant publishedAt) {}
