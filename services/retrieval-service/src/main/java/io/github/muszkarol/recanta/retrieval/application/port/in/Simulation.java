package io.github.muszkarol.recanta.retrieval.application.port.in;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A search as another caller would run it now, limited to some document versions. Used by answer remediation.
 *
 * @param userId     the user the agent acted for, or null for an agent acting on its own
 * @param versionIds versions to search in; empty means every readable version
 * @param reason     why the search is simulated, kept in the audit trail
 */
public record Simulation(String query, @Nullable String userId, String agentId, @Nullable String purpose,
        List<String> versionIds, int topK, @Nullable String modelId, String reason) {

    public Simulation {
        versionIds = List.copyOf(versionIds);
    }
}
