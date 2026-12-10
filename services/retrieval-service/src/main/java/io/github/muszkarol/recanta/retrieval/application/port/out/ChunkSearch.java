package io.github.muszkarol.recanta.retrieval.application.port.out;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Read side of the chunk index. Every query is limited to the tenant, PUBLISHED chunks and the given levels. */
public interface ChunkSearch {

    /** @param levelBySpace highest classification readable in each space */
    List<ChunkHit> dense(String tenantId, Map<String, Integer> levelBySpace, float[] vector, int limit);

    List<ChunkHit> sparse(String tenantId, Map<String, Integer> levelBySpace, String query, int limit);

    /** Chunks of the published version of a document, or of the given version if it is the published one. */
    List<ChunkHit> publishedChunks(String tenantId, String documentId, @Nullable String versionId);
}
