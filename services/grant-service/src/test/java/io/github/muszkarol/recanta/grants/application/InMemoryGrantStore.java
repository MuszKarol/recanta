package io.github.muszkarol.recanta.grants.application;

import io.github.muszkarol.recanta.grants.application.port.out.AgentDirectory;
import io.github.muszkarol.recanta.grants.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

class InMemoryGrantStore implements GrantRepository, AgentDirectory {

    final Map<String, Grant> grants = new LinkedHashMap<>();
    final Map<String, RegisteredAgent> agents = new LinkedHashMap<>();

    @Override
    public void save(Grant grant) {
        grants.put(grant.id(), grant);
    }

    @Override
    public Optional<Grant> find(String tenantId, String grantId) {
        return Optional.ofNullable(grants.get(grantId)).filter(g -> g.tenantId().equals(tenantId));
    }

    @Override
    public List<Grant> findByAgent(String tenantId, String agentId) {
        return grants.values().stream().filter(g -> g.tenantId().equals(tenantId) && g.agentId().equals(agentId))
                .toList();
    }

    @Override
    public List<Grant> list(String tenantId, @Nullable GrantStatus status, int limit) {
        return grants.values().stream().filter(g -> g.tenantId().equals(tenantId))
                .filter(g -> status == null || g.status() == status).limit(limit).toList();
    }

    @Override
    public List<Grant> expired(Instant now, int limit) {
        return grants.values().stream().filter(g -> !g.status().isFinal() && !g.expiresAt().isAfter(now))
                .sorted(Comparator.comparing(Grant::expiresAt)).limit(limit).toList();
    }

    @Override
    public Optional<RegisteredAgent> agent(String tenantId, String agentId) {
        return Optional.ofNullable(agents.get(tenantId + "|" + agentId));
    }

    @Override
    public boolean saveIfNewer(RegisteredAgent agent) {
        String key = agent.tenantId() + "|" + agent.agentId();
        RegisteredAgent known = agents.get(key);
        if (known != null && known.version() >= agent.version()) {
            return false;
        }
        agents.put(key, agent);
        return true;
    }
}
