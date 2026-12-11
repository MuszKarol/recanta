package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

public record DocumentExtractionFailed(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        String reason,
        Instant failedAt) {}
