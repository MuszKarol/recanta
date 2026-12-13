package io.github.muszkarol.recanta.lineage.impact;

import java.util.List;

/** A version in the expanded scope with its chunks: what containment must block. */
public record Target(String spaceId, String documentId, String versionId, List<String> chunkIds) {

    public Target {
        chunkIds = List.copyOf(chunkIds);
    }
}
