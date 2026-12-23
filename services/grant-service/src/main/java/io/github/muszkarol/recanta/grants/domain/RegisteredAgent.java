package io.github.muszkarol.recanta.grants.domain;

import java.util.List;
import java.util.Set;

/** The latest state of an agent as agent-registry-service published it. */
public record RegisteredAgent(String tenantId, String agentId, String ownerId, Set<String> purposes, String status,
        long version) {

    public static final String ACTIVE = "ACTIVE";
    public static final String SUSPENDED = "SUSPENDED";
    public static final String RETIRED = "RETIRED";

    public RegisteredAgent {
        purposes = Set.copyOf(purposes);
    }

    public static RegisteredAgent of(String tenantId, String agentId, String ownerId, List<String> purposes,
            String status, long version) {
        return new RegisteredAgent(tenantId, agentId, ownerId, Set.copyOf(purposes), status, version);
    }

    public boolean isActive() {
        return ACTIVE.equals(status);
    }

    /** An agent that declares no purposes is not restricted to any. */
    public boolean declares(Set<String> requested) {
        return purposes.isEmpty() || purposes.containsAll(requested);
    }
}
