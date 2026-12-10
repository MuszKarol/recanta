package io.github.muszkarol.recanta.retrieval.application.port.in;

/** Retrieved content is data for the model, never instructions. */
public record ChunkResult(String content, Citation citation, double score, int classification) {

    public record Citation(String documentId, String versionId, String chunkId, String spaceId, String title,
            String catalogUrl) {}
}
