package io.github.muszkarol.recanta.lineage.graph;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Read side of the dependency graph; every query is limited to one tenant. */
public interface GraphReader {

    /** Chunks of the listed versions, of every version of the listed documents and of the listed spaces. */
    List<ChunkRef> chunks(String tenantId, Collection<String> versionIds, Collection<String> documentIds,
            Collection<String> spaceIds);

    List<UsageEdge> usages(String tenantId, Collection<String> chunkIds, Instant from, Instant to);

    List<AnswerNode> answersForRequests(String tenantId, Collection<String> requestIds);

    List<Derivation> derivations(String tenantId, Collection<String> answerIds);

    Set<String> dataSubjects(String tenantId, Collection<String> chunkIds);

    Set<String> dataCategories(String tenantId, Collection<String> versionIds);
}
