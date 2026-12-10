package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.retrieval.application.port.out.ChunkHit;
import io.github.muszkarol.recanta.retrieval.application.port.out.ChunkSearch;
import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import io.github.muszkarol.recanta.retrieval.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.retrieval.application.port.out.UsageNotRecordedException;
import io.github.muszkarol.recanta.retrieval.application.port.out.UsagePublisher;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** Test doubles for the outbound ports. Dense search ranks by insertion order, full text by word match. */
class InMemoryRetrieval implements GrantRepository, ContainmentStore, ChunkSearch, UsagePublisher {

    final Map<String, Grant> grants = new LinkedHashMap<>();
    final Map<String, ChunkHit> chunks = new LinkedHashMap<>();
    final Set<String> frozen = new HashSet<>();
    final Set<String> recalled = new HashSet<>();
    final List<KnowledgeUsageEvent> usage = new ArrayList<>();
    boolean brokerDown;
    int searches;

    void chunk(String chunkId, String spaceId, String documentId, String versionId, int position, int level,
            String status, String content) {
        chunks.put(chunkId, new ChunkHit(chunkId, spaceId, documentId, versionId, position, level, status,
                "Zwroty", content, 0));
    }

    @Override
    public void save(Grant grant) {
        grants.put(grant.id(), grant);
    }

    @Override
    public Optional<Grant> findGrant(String tenantId, String grantId) {
        return Optional.ofNullable(grants.get(grantId)).filter(g -> g.tenantId().equals(tenantId));
    }

    @Override
    public List<Grant> findByAgent(String tenantId, String agentId) {
        return grants.values().stream().filter(g -> g.tenantId().equals(tenantId) && g.agentId().equals(agentId))
                .toList();
    }

    @Override
    public Set<String> frozenSpaces(String tenantId, Collection<String> spaceIds) {
        return spaceIds.stream().filter(frozen::contains).collect(Collectors.toSet());
    }

    @Override
    public void setFrozen(String tenantId, String spaceId, boolean value, String reason, Instant at) {
        if (value) {
            frozen.add(spaceId);
        } else {
            frozen.remove(spaceId);
        }
    }

    @Override
    public void markRecalled(String tenantId, String recallId, Collection<String> itemIds, Instant at) {
        recalled.addAll(itemIds);
    }

    @Override
    public Set<String> recalled(String tenantId, Collection<String> itemIds) {
        return itemIds.stream().filter(recalled::contains).collect(Collectors.toSet());
    }

    @Override
    public List<ChunkHit> dense(String tenantId, Map<String, Integer> levelBySpace, float[] vector, int limit) {
        searches++;
        return visible(levelBySpace).limit(limit).toList();
    }

    @Override
    public List<ChunkHit> sparse(String tenantId, Map<String, Integer> levelBySpace, String query, int limit) {
        Set<String> words = Set.of(query.toLowerCase(Locale.ROOT).split("\\s+"));
        return visible(levelBySpace)
                .filter(c -> words.stream().anyMatch(w -> c.content().toLowerCase(Locale.ROOT).contains(w)))
                .limit(limit).toList();
    }

    @Override
    public List<ChunkHit> publishedChunks(String tenantId, String documentId, @Nullable String versionId) {
        return chunks.values().stream()
                .filter(c -> c.documentId().equals(documentId) && c.published()
                        && (versionId == null || c.versionId().equals(versionId)))
                .toList();
    }

    /** Like the SQL filter: published chunks in allowed spaces up to the level. */
    private java.util.stream.Stream<ChunkHit> visible(Map<String, Integer> levelBySpace) {
        return chunks.values().stream().filter(c -> c.published() && levelBySpace.containsKey(c.spaceId())
                && c.classification() <= levelBySpace.get(c.spaceId()));
    }

    @Override
    public void publish(KnowledgeUsageEvent event, boolean failClosed) {
        if (brokerDown) {
            if (failClosed) {
                throw new UsageNotRecordedException("broker down", new IllegalStateException());
            }
            return;
        }
        usage.add(event);
    }
}
