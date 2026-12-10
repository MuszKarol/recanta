package io.github.muszkarol.recanta.catalog.domain;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record Document(
        String id,
        String tenantId,
        String spaceId,
        String title,
        String source,
        List<String> tags,
        @Nullable String activeVersionId,
        Instant createdAt) {

    public Document {
        tags = List.copyOf(tags);
    }

    public Document withActiveVersion(@Nullable String versionId) {
        return new Document(id, tenantId, spaceId, title, source, tags, versionId, createdAt);
    }
}
