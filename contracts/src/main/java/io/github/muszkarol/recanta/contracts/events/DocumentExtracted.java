package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record DocumentExtracted(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        String textObjectUri,
        @Nullable String language,
        int characters,
        Instant extractedAt) {}
