package io.github.muszkarol.recanta.lineage.impact;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import io.github.muszkarol.recanta.lineage.graph.AnswerNode;
import io.github.muszkarol.recanta.lineage.graph.ChunkRef;
import io.github.muszkarol.recanta.lineage.graph.Derivation;
import io.github.muszkarol.recanta.lineage.graph.GraphReader;
import io.github.muszkarol.recanta.lineage.graph.UsageEdge;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * {@code ComputeImpact}: expands the scope into chunks, follows retrievals, answers, recipients and deliveries,
 * then repeats for answers that came back as document versions, up to a depth limit. Only answers that cite a
 * recalled chunk carry the knowledge further; answers that merely had it in their retrievals count as RETRIEVED.
 * Derived versions become targets too, so a recall contains and revokes the knowledge wherever it was copied.
 */
public class ImpactCalculator {

    /** Deliveries into these channels leave an artifact behind rather than reach a person directly. */
    static final Set<DeliveryChannel> ARTIFACT_CHANNELS =
            EnumSet.of(DeliveryChannel.TICKET, DeliveryChannel.DOCUMENT, DeliveryChannel.API, DeliveryChannel.OTHER);

    public record Result(List<Target> targets, ImpactSummary summary, List<Exposure> exposures) {}

    private final GraphReader graph;

    public ImpactCalculator(GraphReader graph) {
        this.graph = graph;
    }

    public Result compute(String tenantId, ImpactScope scope, Instant now, int maxDepth) {
        Instant from = scope.from() != null ? scope.from() : Instant.EPOCH;
        Instant to = scope.to() != null ? scope.to() : now;
        Set<String> agentFilter = Set.copyOf(scope.agentIds());

        List<ChunkRef> initial = graph.chunks(tenantId, scope.versionIds(), scope.documentIds(), scope.spaceIds());
        Parties parties = new Parties();
        Set<String> allChunks = new HashSet<>();
        Set<String> allVersions = new HashSet<>();
        Set<String> requests = new HashSet<>();
        Set<String> answers = new HashSet<>();
        Set<String> citedAnswers = new HashSet<>();

        List<Target> targets = new ArrayList<>(targets(initial, 0, Map.of()));
        List<ChunkRef> frontier = initial;
        int depth = 0;
        boolean truncated = false;
        while (!frontier.isEmpty()) {
            Set<String> chunkIds = frontier.stream().map(ChunkRef::chunkId).collect(Collectors.toSet());
            allChunks.addAll(chunkIds);
            frontier.forEach(c -> allVersions.add(c.versionId()));

            List<UsageEdge> usages = graph.usages(tenantId, chunkIds, from, to).stream()
                    .filter(u -> agentFilter.isEmpty() || agentFilter.contains(u.agentId())).toList();
            Set<String> frontierRequests = new HashSet<>();
            for (UsageEdge u : usages) {
                frontierRequests.add(u.requestId());
                parties.touch(PartyType.AGENT, u.agentId(), ExposureLevel.RETRIEVED, null, u.agentId(),
                        u.requestId(), u.occurredAt());
                parties.touch(PartyType.USER, u.subjectId(), ExposureLevel.RETRIEVED, null, u.agentId(),
                        u.requestId(), u.occurredAt());
            }
            requests.addAll(frontierRequests);

            List<String> citing = new ArrayList<>();
            for (AnswerNode a : graph.answersForRequests(tenantId, frontierRequests)) {
                if (!agentFilter.isEmpty() && !agentFilter.contains(a.agentId())) {
                    continue;
                }
                answers.add(a.answerId());
                if (a.citedChunkIds().stream().noneMatch(chunkIds::contains)) {
                    continue;
                }
                citing.add(a.answerId());
                spread(parties, a);
            }
            citedAnswers.addAll(citing);

            List<String> next = new ArrayList<>();
            Map<String, Derivation> derivedVersions = new LinkedHashMap<>();
            Map<String, Set<String>> via = new HashMap<>();
            for (Derivation d : graph.derivations(tenantId, citing)) {
                parties.touch(PartyType.DOCUMENT_VERSION, d.versionId(), ExposureLevel.PROPAGATED, d.answerId(),
                        null, null, d.detectedAt());
                if (!allVersions.contains(d.versionId())) {
                    derivedVersions.putIfAbsent(d.versionId(), d);
                    via.computeIfAbsent(d.versionId(), v -> new TreeSet<>()).add(d.answerId());
                    if (!next.contains(d.versionId())) {
                        next.add(d.versionId());
                    }
                }
            }
            if (next.isEmpty()) {
                break;
            }
            if (depth >= maxDepth) {
                truncated = true;
                break;
            }
            depth++;
            frontier = graph.chunks(tenantId, next, List.of(), List.of());
            targets.addAll(derivedTargets(frontier, derivedVersions, via, depth));
        }

        List<Exposure> exposures = parties.exposures();
        Map<ExposureLevel, Long> counts = new EnumMap<>(ExposureLevel.class);
        for (ExposureLevel level : ExposureLevel.values()) {
            counts.put(level, exposures.stream().filter(e -> e.level() == level).count());
        }
        long artifacts = count(exposures, PartyType.ARTIFACT) + count(exposures, PartyType.DOCUMENT_VERSION);
        var summary = new ImpactSummary(count(exposures, PartyType.AGENT), count(exposures, PartyType.USER),
                count(exposures, PartyType.EXTERNAL), answers.size(), citedAnswers.size(), artifacts, requests.size(),
                graph.dataSubjects(tenantId, allChunks).size(),
                new TreeSet<>(graph.dataCategories(tenantId, allVersions)).stream().toList(), counts, depth, truncated);
        return new Result(List.copyOf(targets), summary, exposures);
    }

    /** Pseudonym tokens of the people whose data the targets' chunks contain. */
    public List<String> dataSubjects(String tenantId, List<Target> targets) {
        List<String> chunks = targets.stream().flatMap(t -> t.chunkIds().stream()).distinct().toList();
        return chunks.isEmpty() ? List.of() : new TreeSet<>(graph.dataSubjects(tenantId, chunks)).stream().toList();
    }

    private static void spread(Parties parties, AnswerNode a) {
        Instant at = a.reportedAt();
        parties.touch(PartyType.AGENT, a.agentId(), ExposureLevel.CITED, a.answerId(), a.agentId(), null, at);
        parties.touch(PartyType.USER, a.subjectId(), ExposureLevel.CITED, a.answerId(), a.agentId(), null, at);
        Map<String, RecipientType> types = new HashMap<>();
        for (Recipient r : a.recipients()) {
            types.put(r.subjectId(), r.type());
            parties.touch(partyType(r.type()), r.subjectId(), ExposureLevel.DELIVERED, a.answerId(), a.agentId(),
                    null, at);
        }
        for (Delivery d : a.deliveries()) {
            if (ARTIFACT_CHANNELS.contains(d.channel())) {
                parties.touch(PartyType.ARTIFACT, d.target(), ExposureLevel.PROPAGATED, a.answerId(), a.agentId(),
                        null, d.deliveredAt());
            }
            if (d.recipientId() != null && !d.recipientId().isBlank()) {
                parties.touch(partyType(types.getOrDefault(d.recipientId(), RecipientType.USER)), d.recipientId(),
                        ExposureLevel.DELIVERED, a.answerId(), a.agentId(), null, d.deliveredAt());
            }
        }
    }

    private static PartyType partyType(RecipientType type) {
        return switch (type) {
            case USER -> PartyType.USER;
            case AGENT -> PartyType.AGENT;
            case EXTERNAL -> PartyType.EXTERNAL;
        };
    }

    private static long count(List<Exposure> exposures, PartyType type) {
        return exposures.stream().filter(e -> e.type() == type).count();
    }

    private static List<Target> targets(List<ChunkRef> chunks, int depth, Map<String, Set<String>> via) {
        Map<String, List<ChunkRef>> byVersion = new TreeMap<>();
        chunks.forEach(c -> byVersion.computeIfAbsent(c.versionId(), v -> new ArrayList<>()).add(c));
        return byVersion.values().stream()
                .map(cs -> new Target(cs.getFirst().spaceId(), cs.getFirst().documentId(), cs.getFirst().versionId(),
                        cs.stream().map(ChunkRef::chunkId).sorted().toList(), depth,
                        List.copyOf(via.getOrDefault(cs.getFirst().versionId(), Set.of()))))
                .sorted(Comparator.comparing(Target::documentId).thenComparing(Target::versionId))
                .toList();
    }

    /** A derived version not indexed yet has no chunks, but the catalog must still block it. */
    private static List<Target> derivedTargets(List<ChunkRef> chunks, Map<String, Derivation> derived,
            Map<String, Set<String>> via, int depth) {
        List<Target> out = new ArrayList<>(targets(chunks, depth, via));
        Set<String> withChunks = chunks.stream().map(ChunkRef::versionId).collect(Collectors.toSet());
        derived.values().stream().filter(d -> !withChunks.contains(d.versionId()))
                .map(d -> new Target(d.spaceId(), d.documentId(), d.versionId(), List.of(), depth,
                        List.copyOf(via.get(d.versionId()))))
                .forEach(out::add);
        out.sort(Comparator.comparing(Target::documentId).thenComparing(Target::versionId));
        return out;
    }

    private static final class Parties {

        private record Key(PartyType type, String id) {}

        private static final class Agg {
            ExposureLevel level = ExposureLevel.RETRIEVED;
            final Set<String> answers = new TreeSet<>();
            final Set<String> agents = new TreeSet<>();
            final Set<String> requests = new HashSet<>();
            @Nullable Instant first;
            @Nullable Instant last;
        }

        private final Map<Key, Agg> parties = new LinkedHashMap<>();

        void touch(PartyType type, String id, ExposureLevel level, @Nullable String answerId,
                @Nullable String agentId, @Nullable String requestId, @Nullable Instant at) {
            Agg agg = parties.computeIfAbsent(new Key(type, id), k -> new Agg());
            agg.level = agg.level.max(level);
            if (answerId != null) {
                agg.answers.add(answerId);
            }
            if (agentId != null) {
                agg.agents.add(agentId);
            }
            if (requestId != null) {
                agg.requests.add(requestId);
            }
            if (at != null) {
                agg.first = agg.first == null || at.isBefore(agg.first) ? at : agg.first;
                agg.last = agg.last == null || at.isAfter(agg.last) ? at : agg.last;
            }
        }

        List<Exposure> exposures() {
            return parties.entrySet().stream()
                    .sorted(Comparator.comparing((Map.Entry<Key, Agg> e) -> e.getKey().type())
                            .thenComparing(e -> e.getKey().id()))
                    .map(e -> {
                        Agg a = e.getValue();
                        Instant first = a.first != null ? a.first : Instant.EPOCH;
                        return new Exposure(e.getKey().type(), e.getKey().id(), a.level, List.copyOf(a.answers),
                                List.copyOf(a.agents), a.requests.size(), first, a.last != null ? a.last : first);
                    })
                    .toList();
        }
    }
}
