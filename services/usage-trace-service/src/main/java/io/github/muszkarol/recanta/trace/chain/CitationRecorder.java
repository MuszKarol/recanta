package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import io.github.muszkarol.recanta.contracts.model.Caller;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Chains one CITED row per cited chunk that the answer's requests retrieved. The ledger accepted the report
 * after its own copy of the retrievals arrived, so a missing retrieval here is only lag and is retried.
 */
public class CitationRecorder {

    private final TraceStore store;
    private final TraceRecorder recorder;

    public CitationRecorder(TraceStore store, TraceRecorder recorder) {
        this.store = store;
        this.recorder = recorder;
    }

    public List<ChainedRecord> record(AnswerReported answer) {
        Caller c = answer.caller();
        Set<String> wanted = Set.copyOf(answer.requestIds());
        List<UsageRecord> retrieved = store.retrievedByRequests(c.tenantId(), wanted);
        Set<String> found = retrieved.stream().map(UsageRecord::requestId).collect(Collectors.toSet());
        if (!found.containsAll(wanted)) {
            Set<String> missing = new LinkedHashSet<>(answer.requestIds());
            missing.removeAll(found);
            throw new IllegalStateException("Retrievals not traced yet: " + missing);
        }
        Map<String, UsageRecord> byChunk = new LinkedHashMap<>();
        retrieved.stream().filter(r -> r.chunkId() != null).forEach(r -> byChunk.putIfAbsent(r.chunkId(), r));
        List<UsageRecord> citations = answer.citedChunkIds().stream().distinct()
                .filter(byChunk::containsKey)
                .map(byChunk::get)
                .map(r -> new UsageRecord(c.tenantId(), answer.answerId(), answer.reportedAt(), "CITED",
                        r.requestId(), r.traceId(), c.subjectId(), c.actorId(), c.clientId(), c.purpose(),
                        r.channel(), "report_answer", r.grantId(), r.queryHash(), r.spaceId(), r.documentId(),
                        r.versionId(), r.chunkId(), r.classification(), r.rank(), r.score(), null))
                .toList();
        return recorder.append(c.tenantId(), citations);
    }
}
