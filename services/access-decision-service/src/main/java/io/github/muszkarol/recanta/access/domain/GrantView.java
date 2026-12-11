package io.github.muszkarol.recanta.access.domain;

import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The terms of a grant as grant-service published them. */
public record GrantView(
        String id,
        String tenantId,
        String agentId,
        Set<String> spaceIds,
        Set<String> purposes,
        int maxLevel,
        String anonymization,
        Set<String> allowedModels,
        int maxChunks,
        Instant expiresAt,
        String status,
        @Nullable String statusReason,
        Instant updatedAt) {

    public GrantView {
        spaceIds = Set.copyOf(spaceIds);
        purposes = Set.copyOf(purposes);
        allowedModels = Set.copyOf(allowedModels);
    }

    public boolean isActive(Instant now) {
        return "ACTIVE".equals(status) && now.isBefore(expiresAt);
    }

    public boolean covers(String spaceId) {
        return spaceIds.contains(spaceId);
    }
}
