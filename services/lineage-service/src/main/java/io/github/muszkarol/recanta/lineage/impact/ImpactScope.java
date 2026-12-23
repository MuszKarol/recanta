package io.github.muszkarol.recanta.lineage.impact;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What a recall covers. Versions, documents and spaces are combined; agents, when given, narrow the reach.
 *
 * @param from     start of the usage window; the beginning of the trace when absent
 * @param to       end of the usage window; the time of computation when absent
 * @param maxDepth how many times to follow answers that became documents; the service default when absent
 */
public record ImpactScope(
        @Nullable String recallId,
        List<String> versionIds,
        List<String> documentIds,
        List<String> spaceIds,
        List<String> agentIds,
        @Nullable Instant from,
        @Nullable Instant to,
        @Nullable Integer maxDepth) {

    public ImpactScope {
        versionIds = versionIds == null ? List.of() : List.copyOf(versionIds);
        documentIds = documentIds == null ? List.of() : List.copyOf(documentIds);
        spaceIds = spaceIds == null ? List.of() : List.copyOf(spaceIds);
        agentIds = agentIds == null ? List.of() : List.copyOf(agentIds);
    }

    public boolean targetsNothing() {
        return versionIds.isEmpty() && documentIds.isEmpty() && spaceIds.isEmpty();
    }
}
