package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param change APPROVED, REVOKED, SUSPENDED, REINSTATED or EXPIRED
 * @param grant  the grant's terms after the change, so consumers can keep a copy; absent from MVP producers
 */
public record GrantChanged(
        String tenantId,
        String grantId,
        String agentId,
        List<String> spaceIds,
        String change,
        String reason,
        Instant changedAt,
        @Nullable GrantSnapshot grant) {

    public GrantChanged {
        spaceIds = List.copyOf(spaceIds);
    }

    public GrantChanged(String tenantId, String grantId, String agentId, List<String> spaceIds, String change,
            String reason, Instant changedAt) {
        this(tenantId, grantId, agentId, spaceIds, change, reason, changedAt, null);
    }

    public record GrantSnapshot(
            List<String> purposes,
            int maxLevel,
            String anonymization,
            List<String> allowedModels,
            int maxChunks,
            Instant expiresAt,
            String status,
            String requestedBy,
            List<String> approvals,
            @Nullable String statusReason,
            Instant createdAt,
            Instant updatedAt) {

        public GrantSnapshot {
            purposes = List.copyOf(purposes);
            allowedModels = List.copyOf(allowedModels);
            approvals = List.copyOf(approvals);
        }
    }
}
