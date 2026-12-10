package io.github.muszkarol.recanta.sdk.model;

import java.util.List;

/** @param requestId identifies this retrieval in the usage trace; answer reports refer to it */
public record SearchResponse(String requestId, List<ChunkResult> results) {

    public SearchResponse {
        results = results == null ? List.of() : List.copyOf(results);
    }
}
