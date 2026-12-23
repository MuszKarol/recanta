package io.github.muszkarol.recanta.agents.application;

import io.github.muszkarol.recanta.agents.domain.Agent;
import io.github.muszkarol.recanta.agents.domain.AgentStatus;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

class InMemoryAgentStore implements AgentStore {

    final Map<String, Agent> agents = new ConcurrentHashMap<>();

    @Override
    public Optional<Agent> find(String tenantId, String agentId) {
        return Optional.ofNullable(agents.get(tenantId + "/" + agentId));
    }

    @Override
    public List<Agent> list(String tenantId, @Nullable AgentStatus status, @Nullable String ownerId) {
        return agents.values().stream().filter(a -> a.tenantId().equals(tenantId))
                .filter(a -> status == null || a.status() == status)
                .filter(a -> ownerId == null || a.ownerId().equals(ownerId))
                .sorted(Comparator.comparing(Agent::agentId)).toList();
    }

    @Override
    public void insert(Agent agent) {
        agents.put(agent.tenantId() + "/" + agent.agentId(), agent);
    }

    @Override
    public boolean update(Agent agent) {
        String key = agent.tenantId() + "/" + agent.agentId();
        Agent current = agents.get(key);
        if (current == null || current.version() != agent.version() - 1) {
            return false;
        }
        agents.put(key, agent);
        return true;
    }
}
