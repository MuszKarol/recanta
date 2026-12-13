package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** @param approvedBy steward id, or null when an automatic rule approved a low-risk document */
public record DocumentApproved(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        @Nullable String approvedBy,
        boolean automatic,
        Instant approvedAt,
        int classification,
        String anonymizedObjectUri,
        String title) {}
