package io.github.muszkarol.recanta.lineage.graph;

import io.github.muszkarol.recanta.contracts.events.AnswerReingested;
import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import java.util.List;

/** Turns integration events into graph edges. */
public class GraphProjector {

    private final GraphWriter graph;

    public GraphProjector(GraphWriter graph) {
        this.graph = graph;
    }

    public void on(VersionIndexed e) {
        graph.putVersionChunks(e.tenantId(), e.spaceId(), e.documentId(), e.versionId(), e.chunkIds(),
                e.subjectTokensByChunk());
    }

    public void on(DocumentPiiProcessed e) {
        graph.putDataCategories(e.tenantId(), e.versionId(), e.findingsByType().entrySet().stream()
                .filter(f -> f.getValue() > 0).map(java.util.Map.Entry::getKey).sorted().toList());
    }

    /** Denials carry no chunks and citations arrive with answer reports, so only retrievals are kept. */
    public void on(KnowledgeUsageEvent e) {
        if (e.type() != UsageType.RETRIEVED || e.chunks().isEmpty()) {
            return;
        }
        String agent = agentId(e.caller());
        List<UsageEdge> edges = e.chunks().stream()
                .map(c -> new UsageEdge(e.requestId(), c.chunkId(), agent, e.caller().subjectId(), e.occurredAt()))
                .toList();
        graph.putUsages(e.caller().tenantId(), edges);
    }

    public void on(AnswerReported e) {
        graph.putAnswer(e.caller().tenantId(), new AnswerNode(e.answerId(), agentId(e.caller()),
                e.caller().subjectId(), e.reportedAt(), e.requestIds(), e.citedChunkIds(), e.recipients(),
                e.deliveries()));
    }

    public void on(AnswerReingested e) {
        graph.putDerivation(e.tenantId(), new Derivation(e.answerId(), e.spaceId(), e.documentId(), e.versionId(),
                e.detectedAt()));
    }

    /** Same rule as the caller context: the actor for delegated tokens, otherwise the client, then the subject. */
    static String agentId(Caller caller) {
        if (caller.actorId() != null) {
            return caller.actorId();
        }
        return caller.clientId() != null ? caller.clientId() : caller.subjectId();
    }
}
