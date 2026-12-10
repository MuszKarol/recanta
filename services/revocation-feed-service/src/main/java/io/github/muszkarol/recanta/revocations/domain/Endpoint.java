package io.github.muszkarol.recanta.revocations.domain;

import java.net.URI;
import org.jspecify.annotations.Nullable;

/** The latest known webhook of an agent, projected from AgentChanged. */
public record Endpoint(String tenantId, String agentId, @Nullable URI url, boolean active, long version) {

    public boolean receivesWebhooks() {
        return active && url != null;
    }
}
