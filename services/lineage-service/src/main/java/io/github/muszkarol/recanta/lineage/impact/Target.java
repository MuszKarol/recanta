package io.github.muszkarol.recanta.lineage.impact;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A version in the expanded scope with its chunks: what containment must block.
 *
 * @param depth        0 for versions in the recall scope, n for versions derived from answers n hops away
 * @param viaAnswerIds answers that came back as this version; empty at depth 0
 */
public record Target(String spaceId, String documentId, String versionId, List<String> chunkIds,
        @Nullable Integer depth, @Nullable List<String> viaAnswerIds) {

    public Target {
        chunkIds = List.copyOf(chunkIds);
        depth = depth == null ? 0 : depth;
        viaAnswerIds = viaAnswerIds == null ? List.of() : List.copyOf(viaAnswerIds);
    }

    public Target(String spaceId, String documentId, String versionId, List<String> chunkIds) {
        this(spaceId, documentId, versionId, chunkIds, 0, List.of());
    }

    public boolean derived() {
        return depth > 0;
    }
}
