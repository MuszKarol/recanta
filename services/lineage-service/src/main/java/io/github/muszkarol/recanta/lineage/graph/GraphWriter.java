package io.github.muszkarol.recanta.lineage.graph;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Write side of the dependency graph, fed by integration events; every write is idempotent. */
public interface GraphWriter {

    void putVersionChunks(String tenantId, String spaceId, String documentId, String versionId, List<String> chunkIds,
            Map<String, List<String>> subjectTokensByChunk);

    void putDataCategories(String tenantId, String versionId, Collection<String> categories);

    void putUsages(String tenantId, List<UsageEdge> usages);

    /** Replaces the stored answer, so a later report with more deliveries wins. */
    void putAnswer(String tenantId, AnswerNode answer);

    /** Stored even before the answer is known: only answers that cite recalled chunks are followed. */
    void putDerivation(String tenantId, Derivation derivation);
}
