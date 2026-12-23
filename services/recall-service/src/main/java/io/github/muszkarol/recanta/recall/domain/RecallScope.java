package io.github.muszkarol.recanta.recall.domain;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record RecallScope(
        List<String> versionIds,
        List<String> documentIds,
        List<String> spaceIds,
        List<String> agentIds,
        @Nullable Instant from,
        @Nullable Instant to) {

    public RecallScope {
        versionIds = versionIds == null ? List.of() : List.copyOf(versionIds);
        documentIds = documentIds == null ? List.of() : List.copyOf(documentIds);
        spaceIds = spaceIds == null ? List.of() : List.copyOf(spaceIds);
        agentIds = agentIds == null ? List.of() : List.copyOf(agentIds);
    }

    public boolean targetsNothing() {
        return versionIds.isEmpty() && documentIds.isEmpty() && spaceIds.isEmpty();
    }
}
