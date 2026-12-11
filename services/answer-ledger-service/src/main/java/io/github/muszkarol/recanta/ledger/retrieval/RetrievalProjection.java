package io.github.muszkarol.recanta.ledger.retrieval;

import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import java.util.List;

/** Keeps the retrievals an answer report may refer to; the hash chain stays in usage-trace-service. */
public class RetrievalProjection {

    private final RetrievalStore store;

    public RetrievalProjection(RetrievalStore store) {
        this.store = store;
    }

    public void onUsage(KnowledgeUsageEvent e) {
        if (e.type() != UsageType.RETRIEVED) {
            return;
        }
        Caller c = e.caller();
        String agentId = agentId(c);
        if (e.chunks().isEmpty()) {
            store.record(List.of(new Retrieval(c.tenantId(), e.requestId(), c.subjectId(), agentId, null,
                    e.occurredAt())));
            return;
        }
        store.record(e.chunks().stream().map(chunk -> new Retrieval(c.tenantId(), e.requestId(), c.subjectId(),
                agentId, chunk.chunkId(), e.occurredAt())).toList());
    }

    /** Resolved like {@code CallerContext.agentId()}. */
    private static String agentId(Caller c) {
        if (c.actorId() != null) {
            return c.actorId();
        }
        return c.clientId() != null ? c.clientId() : c.subjectId();
    }
}
