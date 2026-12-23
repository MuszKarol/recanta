package io.github.muszkarol.recanta.retrieval.application.port.out;

/** A chunk row from the search index; {@code score} is the similarity or text rank of the query that found it. */
public record ChunkHit(
        String chunkId,
        String spaceId,
        String documentId,
        String versionId,
        int position,
        int classification,
        String status,
        String title,
        String content,
        double score) {

    public static final String PUBLISHED = "PUBLISHED";

    public boolean published() {
        return PUBLISHED.equals(status);
    }
}
