package io.github.muszkarol.recanta.lineage.graph;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Single-tenant test double of the graph store. */
public class InMemoryGraph implements GraphReader, GraphWriter {

    public final List<ChunkRef> chunks = new ArrayList<>();
    public final Map<String, Set<String>> subjects = new HashMap<>();
    public final Map<String, Set<String>> categories = new HashMap<>();
    public final List<UsageEdge> usages = new ArrayList<>();
    public final Map<String, AnswerNode> answers = new LinkedHashMap<>();
    public final List<Derivation> derivations = new ArrayList<>();

    @Override
    public void putVersionChunks(String tenantId, String spaceId, String documentId, String versionId,
            List<String> chunkIds, Map<String, List<String>> subjectTokensByChunk) {
        chunkIds.forEach(c -> chunks.add(new ChunkRef(spaceId, documentId, versionId, c)));
        subjectTokensByChunk.forEach((c, t) -> subjects.computeIfAbsent(c, k -> new HashSet<>()).addAll(t));
    }

    @Override
    public void putDataCategories(String tenantId, String versionId, Collection<String> values) {
        categories.computeIfAbsent(versionId, k -> new HashSet<>()).addAll(values);
    }

    @Override
    public void putUsages(String tenantId, List<UsageEdge> edges) {
        usages.addAll(edges);
    }

    @Override
    public void putAnswer(String tenantId, AnswerNode answer) {
        answers.put(answer.answerId(), answer);
    }

    @Override
    public void putDerivation(String tenantId, Derivation derivation) {
        derivations.add(derivation);
    }

    @Override
    public List<ChunkRef> chunks(String tenantId, Collection<String> versionIds, Collection<String> documentIds,
            Collection<String> spaceIds) {
        return chunks.stream().filter(c -> versionIds.contains(c.versionId()) || documentIds.contains(c.documentId())
                || spaceIds.contains(c.spaceId())).toList();
    }

    @Override
    public List<UsageEdge> usages(String tenantId, Collection<String> chunkIds, Instant from, Instant to) {
        return usages.stream().filter(u -> chunkIds.contains(u.chunkId()) && !u.occurredAt().isBefore(from)
                && !u.occurredAt().isAfter(to)).toList();
    }

    @Override
    public List<AnswerNode> answersForRequests(String tenantId, Collection<String> requestIds) {
        return answers.values().stream().filter(a -> a.requestIds().stream().anyMatch(requestIds::contains)).toList();
    }

    @Override
    public List<Derivation> derivations(String tenantId, Collection<String> answerIds) {
        return derivations.stream().filter(d -> answerIds.contains(d.answerId())).toList();
    }

    @Override
    public Set<String> dataSubjects(String tenantId, Collection<String> chunkIds) {
        Set<String> out = new HashSet<>();
        chunkIds.forEach(c -> out.addAll(subjects.getOrDefault(c, Set.of())));
        return out;
    }

    @Override
    public Set<String> dataCategories(String tenantId, Collection<String> versionIds) {
        Set<String> out = new HashSet<>();
        versionIds.forEach(v -> out.addAll(categories.getOrDefault(v, Set.of())));
        return out;
    }
}
