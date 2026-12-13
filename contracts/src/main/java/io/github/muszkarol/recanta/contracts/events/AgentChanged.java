package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Current state of a registered agent after any change; consumers keep the latest per agent. */
public record AgentChanged(
        String tenantId,
        String agentId,
        String name,
        String ownerId,
        List<String> purposes,
        String status,
        @Nullable String webhookUrl,
        long version,
        Instant changedAt) {

    public AgentChanged {
        purposes = List.copyOf(purposes);
    }
}
