package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;

/** @param change APPROVED, REVOKED, SUSPENDED, REINSTATED or EXPIRED */
public record GrantChanged(
        String tenantId,
        String grantId,
        String agentId,
        List<String> spaceIds,
        String change,
        String reason,
        Instant changedAt) {

    public GrantChanged {
        spaceIds = List.copyOf(spaceIds);
    }
}
