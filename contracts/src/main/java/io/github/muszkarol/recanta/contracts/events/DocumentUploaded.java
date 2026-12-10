package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

public record DocumentUploaded(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        int versionNumber,
        String rawObjectUri,
        String contentType,
        String sha256,
        String uploadedBy,
        Instant uploadedAt) {}
