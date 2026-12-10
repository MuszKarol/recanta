package io.github.muszkarol.recanta.agents.application;

import io.github.muszkarol.recanta.agents.domain.Agent;
import io.github.muszkarol.recanta.agents.domain.AgentStatus;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface AgentStore {

    Optional<Agent> find(String tenantId, String agentId);

    List<Agent> list(String tenantId, @Nullable AgentStatus status, @Nullable String ownerId);

    void insert(Agent agent);

    /** Saves the agent if the stored version is one lower; returns false on a concurrent change. */
    boolean update(Agent agent);
}
