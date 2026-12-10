package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.UsedChunk;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Turns a usage event into trace rows: one per chunk, or one without chunk data. */
public class UsageIngestService {

    private final TraceRecorder recorder;

    public UsageIngestService(TraceRecorder recorder) {
        this.recorder = recorder;
    }

    public List<ChainedRecord> ingest(KnowledgeUsageEvent e) {
        Caller c = e.caller();
        if (e.chunks().isEmpty()) {
            return recorder.append(c.tenantId(), List.of(row(e, null)));
        }
        return recorder.append(c.tenantId(), e.chunks().stream().map(chunk -> row(e, chunk)).toList());
    }

    private static UsageRecord row(KnowledgeUsageEvent e, @Nullable UsedChunk chunk) {
        Caller c = e.caller();
        return new UsageRecord(c.tenantId(), e.eventId(), e.occurredAt(), e.type().name(), e.requestId(), e.traceId(),
                c.subjectId(), c.actorId(), c.clientId(), c.purpose(), e.channel().name(), e.toolName(), e.grantId(),
                e.queryHash(),
                chunk == null ? null : chunk.spaceId(),
                chunk == null ? null : chunk.documentId(),
                chunk == null ? null : chunk.versionId(),
                chunk == null ? null : chunk.chunkId(),
                chunk == null ? null : chunk.classification(),
                chunk == null ? null : chunk.rank(),
                chunk == null ? null : chunk.score(),
                e.denialReason());
    }
}
