package io.github.muszkarol.recanta.retrieval.application.port.in;

import java.util.List;

public record SearchResult(String requestId, List<ChunkResult> results) {

    public SearchResult {
        results = List.copyOf(results);
    }
}
