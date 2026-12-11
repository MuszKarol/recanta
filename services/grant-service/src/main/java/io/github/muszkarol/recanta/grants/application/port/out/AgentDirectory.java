package io.github.muszkarol.recanta.grants.application.port.out;

import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import java.util.Optional;

/** Copy of agent-registry-service's agents, kept from {@code agent.changed}. */
public interface AgentDirectory {

    Optional<RegisteredAgent> agent(String tenantId, String agentId);

    /** Stores the agent unless a newer version is already known; returns whether it was stored. */
    boolean saveIfNewer(RegisteredAgent agent);
}
