package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import io.github.muszkarol.recanta.contracts.model.UsedChunk;
import io.github.muszkarol.recanta.retrieval.application.AccessScope.SpaceGrant;
import io.github.muszkarol.recanta.retrieval.application.port.in.ChunkResult.Citation;
import io.github.muszkarol.recanta.retrieval.application.port.in.ChunkResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.DocumentView;
import io.github.muszkarol.recanta.retrieval.application.port.in.RequestOrigin;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchQuery;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.Simulation;
import io.github.muszkarol.recanta.retrieval.application.port.in.SpaceView;
import io.github.muszkarol.recanta.retrieval.application.port.out.ChunkHit;
import io.github.muszkarol.recanta.retrieval.application.port.out.ChunkSearch;
import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import io.github.muszkarol.recanta.retrieval.application.port.out.QueryEmbedder;
import io.github.muszkarol.recanta.retrieval.application.port.out.UsageNotRecordedException;
import io.github.muszkarol.recanta.retrieval.application.port.out.UsagePublisher;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.ChunkStitcher;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.QueryHash;
import io.github.muszkarol.recanta.retrieval.domain.RankFusion;
import io.github.muszkarol.recanta.retrieval.domain.Redactor;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hybrid search with access checks before and after the index query, redaction to the grant level and a usage
 * event for every answer and denial. Classified results are returned only once their usage event is stored.
 */
public class RetrievalService {

    public static final String SEARCH_SCOPE = "knowledge:search";
    public static final String READ_SCOPE = "knowledge:read";
    /** For services that search as someone else, such as answer remediation in steward-agent. */
    public static final String SIMULATE_SCOPE = "knowledge:simulate";

    private static final Logger log = LoggerFactory.getLogger(RetrievalService.class);

    private final AccessScopes access;
    private final ChunkSearch search;
    private final QueryEmbedder embedder;
    private final ContainmentStore containment;
    private final UsagePublisher usage;
    private final RetrievalSettings settings;
    private final AuditClient audit;
    private final Supplier<@Nullable String> traceIds;
    private final Clock clock;

    public RetrievalService(AccessScopes access, ChunkSearch search, QueryEmbedder embedder,
            ContainmentStore containment, UsagePublisher usage, RetrievalSettings settings, AuditClient audit,
            Supplier<@Nullable String> traceIds, Clock clock) {
        this.access = access;
        this.search = search;
        this.embedder = embedder;
        this.containment = containment;
        this.usage = usage;
        this.settings = settings;
        this.audit = audit;
        this.traceIds = traceIds;
        this.clock = clock;
    }

    public SearchResult search(CallerContext caller, SearchQuery q) {
        Instant now = clock.instant();
        String requestId = Ids.newId("req", now);
        String queryHash = QueryHash.of(caller.tenantId(), q.query());
        RequestOrigin origin = new RequestOrigin(q.channel(), q.toolName(), q.modelId());
        AccessScope scope = guarded(caller, origin, requestId, queryHash, now,
                () -> access.resolve(caller, SEARCH_SCOPE, settings.model(q.modelId()), q.spaces()));

        List<Ranked> ranked = rank(caller.tenantId(), scope, q.query(), q.topK(), List.of());
        List<ChunkResult> results = new ArrayList<>();
        List<UsedChunk> used = new ArrayList<>();
        for (int i = 0; i < ranked.size(); i++) {
            Ranked r = ranked.get(i);
            results.add(result(r, scope));
            used.add(new UsedChunk(r.hit().spaceId(), r.hit().documentId(), r.hit().versionId(), r.hit().chunkId(),
                    r.hit().classification(), i + 1, (float) r.score()));
        }
        record(caller, origin, requestId, queryHash, now,
                scope.grantIds(ranked.stream().map(r -> r.hit().spaceId()).toList()), used);
        return new SearchResult(requestId, results);
    }

    /**
     * Searches as the subject of {@code s} would now, within the given versions. Nothing reaches the subject, so
     * no usage is recorded; the simulation is audited instead, with its reason and the chunks it found.
     */
    public List<ChunkResult> simulate(CallerContext service, Simulation s) {
        if (!service.hasScope(SIMULATE_SCOPE)) {
            throw new RetrievalDenied(DenialReason.MISSING_SCOPE, "Token lacks scope " + SIMULATE_SCOPE);
        }
        CallerContext subject = s.userId() == null
                ? new CallerContext(service.tenantId(), s.agentId(), null, s.agentId(), s.purpose(), null, null,
                        Set.of(SEARCH_SCOPE))
                : new CallerContext(service.tenantId(), s.userId(), s.agentId(), s.agentId(), s.purpose(), null, null,
                        Set.of(SEARCH_SCOPE));
        Map<String, String> details = new LinkedHashMap<>();
        details.put("agent", s.agentId());
        if (s.userId() != null) {
            details.put("user", s.userId());
        }
        details.put("reason", s.reason());
        details.put("versions", String.join(",", s.versionIds()));
        AccessScope scope;
        try {
            scope = access.simulate(subject, SEARCH_SCOPE, settings.model(s.modelId()), s.reason());
        } catch (RetrievalDenied e) {
            details.put("denial", e.reason().name());
            simulated(service, details, "DENY");
            throw e;
        }
        List<ChunkResult> results = rank(service.tenantId(), scope, s.query(), s.topK(), s.versionIds()).stream()
                .map(r -> result(r, scope)).toList();
        details.put("chunks", String.join(",", results.stream().map(r -> r.citation().chunkId()).toList()));
        simulated(service, details, "ALLOW");
        return results;
    }

    private void simulated(CallerContext service, Map<String, String> details, String decision) {
        audit.record(new AuditEvent(clock.instant(), service.tenantId(), "SYSTEM", service.agentId(),
                "knowledge.simulated", "agent", details.get("agent"), decision, traceIds.get(), details));
    }

    private record Ranked(ChunkHit hit, double score) {}

    private List<Ranked> rank(String tenantId, AccessScope scope, String query, int topK,
            Collection<String> versionIds) {
        Map<String, Integer> levels = scope.levelBySpace();
        float[] vector = embedder.embed(query);
        List<ChunkHit> dense = search.dense(tenantId, levels, versionIds, vector, settings.candidates());
        List<ChunkHit> sparse = search.sparse(tenantId, levels, versionIds, query, settings.candidates());
        Map<String, ChunkHit> byId = new LinkedHashMap<>();
        dense.forEach(h -> byId.putIfAbsent(h.chunkId(), h));
        sparse.forEach(h -> byId.putIfAbsent(h.chunkId(), h));
        Map<String, Double> fused = RankFusion.reciprocal(
                List.of(dense.stream().map(ChunkHit::chunkId).toList(), sparse.stream().map(ChunkHit::chunkId).toList()),
                settings.rrfK());

        Set<String> recalled = recalledAmong(tenantId, byId.values());
        int limit = Math.min(topK, scope.maxChunks());
        List<Ranked> accepted = new ArrayList<>();
        for (Map.Entry<String, Double> e : fused.entrySet()) {
            if (accepted.size() == limit) {
                break;
            }
            ChunkHit hit = byId.get(e.getKey());
            if (stillAllowed(hit, scope, recalled)) {
                accepted.add(new Ranked(hit, e.getValue()));
            }
        }
        return accepted;
    }

    private ChunkResult result(Ranked r, AccessScope scope) {
        SpaceGrant grant = scope.grant(r.hit().spaceId());
        Anonymization level = grant == null ? Anonymization.MASKED : grant.anonymization();
        return new ChunkResult(Redactor.apply(r.hit().content(), level), citation(r.hit()), r.score(),
                r.hit().classification());
    }

    public DocumentView document(CallerContext caller, String documentId, @Nullable String versionId,
            RequestOrigin origin) {
        Instant now = clock.instant();
        String requestId = Ids.newId("req", now);
        String queryHash = QueryHash.of(caller.tenantId(), "document:" + documentId + ":" + versionId);
        AccessScope scope = guarded(caller, origin, requestId, queryHash, now,
                () -> access.resolve(caller, READ_SCOPE, settings.model(origin.modelId()), List.of()));

        List<ChunkHit> chunks = search.publishedChunks(caller.tenantId(), documentId, versionId).stream()
                .sorted(Comparator.comparingInt(ChunkHit::position)).toList();
        Set<String> recalled = recalledAmong(caller.tenantId(), chunks);
        if (chunks.isEmpty() || !chunks.stream().allMatch(c -> stillAllowed(c, scope, recalled))) {
            throw denied(caller, origin, requestId, queryHash, now,
                    new RetrievalDenied(DenialReason.NOT_FOUND, "Document " + documentId + " not found"));
        }
        ChunkHit first = chunks.getFirst();
        SpaceGrant grant = scope.grant(first.spaceId());
        Anonymization level = grant == null ? Anonymization.MASKED : grant.anonymization();
        String content = ChunkStitcher.stitch(chunks.stream().map(c -> Redactor.apply(c.content(), level)).toList());
        int classification = chunks.stream().mapToInt(ChunkHit::classification).max().orElse(0);
        List<UsedChunk> used = new ArrayList<>();
        for (ChunkHit c : chunks) {
            used.add(new UsedChunk(c.spaceId(), c.documentId(), c.versionId(), c.chunkId(), c.classification(),
                    c.position() + 1, 1f));
        }
        record(caller, origin, requestId, queryHash, now, scope.grantIds(List.of(first.spaceId())), used);
        return new DocumentView(documentId, first.versionId(), first.spaceId(), first.title(), content,
                classification, settings.citationUrl(documentId, first.versionId()), requestId);
    }

    public List<SpaceView> spaces(CallerContext caller, @Nullable String modelId) {
        AccessScope scope = access.resolve(caller, SEARCH_SCOPE, settings.model(modelId), List.of());
        return scope.spaces().entrySet().stream()
                .map(e -> new SpaceView(e.getKey(), e.getValue().maxLevel()))
                .sorted(Comparator.comparing(SpaceView::spaceId))
                .toList();
    }

    private boolean stillAllowed(ChunkHit hit, AccessScope scope, Set<String> recalled) {
        return hit.published() && scope.allows(hit.spaceId(), hit.classification())
                && !recalled.contains(hit.chunkId()) && !recalled.contains(hit.versionId());
    }

    private Set<String> recalledAmong(String tenantId, Collection<ChunkHit> hits) {
        if (hits.isEmpty()) {
            return Set.of();
        }
        Set<String> ids = new HashSet<>();
        hits.forEach(h -> {
            ids.add(h.chunkId());
            ids.add(h.versionId());
        });
        return containment.recalled(tenantId, ids);
    }

    private Citation citation(ChunkHit hit) {
        return new Citation(hit.documentId(), hit.versionId(), hit.chunkId(), hit.spaceId(), hit.title(),
                settings.citationUrl(hit.documentId(), hit.versionId()));
    }

    private AccessScope guarded(CallerContext caller, RequestOrigin origin, String requestId, String queryHash,
            Instant now, Supplier<AccessScope> resolve) {
        try {
            return resolve.get();
        } catch (RetrievalDenied e) {
            throw denied(caller, origin, requestId, queryHash, now, e);
        }
    }

    private RetrievalDenied denied(CallerContext caller, RequestOrigin origin, String requestId, String queryHash, Instant now,
            RetrievalDenied denied) {
        KnowledgeUsageEvent event = event(UsageType.DENIED, caller, origin, requestId, queryHash, now, null,
                List.of(), denied.reason().name());
        try {
            usage.publish(event, false);
        } catch (RuntimeException e) {
            log.warn("Could not record denial {} for request {}", denied.reason(), requestId, e);
        }
        return denied;
    }

    private void record(CallerContext caller, RequestOrigin origin, String requestId, String queryHash, Instant now,
            String grantIds, List<UsedChunk> used) {
        boolean failClosed = used.stream().anyMatch(c -> c.classification() >= settings.failClosedLevel());
        KnowledgeUsageEvent event = event(UsageType.RETRIEVED, caller, origin, requestId, queryHash, now,
                grantIds.isEmpty() ? null : grantIds, used, null);
        try {
            usage.publish(event, failClosed);
        } catch (UsageNotRecordedException e) {
            throw new RetrievalDenied(DenialReason.TRACE_UNAVAILABLE, "Usage trace unavailable; no trace, no answer", e);
        }
    }

    private KnowledgeUsageEvent event(UsageType type, CallerContext caller, RequestOrigin origin, String requestId,
            String queryHash, Instant now, @Nullable String grantId, List<UsedChunk> chunks,
            @Nullable String denialReason) {
        Caller who = new Caller(caller.tenantId(), caller.subjectId(), caller.actorId(), caller.clientId(),
                caller.purpose(), caller.sessionId(), caller.tokenId(), caller.scopes().stream().sorted().toList());
        return new KnowledgeUsageEvent(UUID.randomUUID().toString(), now, type, requestId, traceIds.get(),
                origin.channel(), origin.toolName(), grantId, queryHash, who, chunks, denialReason);
    }
}
