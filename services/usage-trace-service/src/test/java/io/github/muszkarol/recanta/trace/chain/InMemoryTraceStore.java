package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class InMemoryTraceStore implements TraceStore {

    public final List<ChainedRecord> rows = new ArrayList<>();
    public final Map<String, ChainHead> heads = new LinkedHashMap<>();

    @Override
    public ChainHead lockHead(String tenantId) {
        return heads.computeIfAbsent(tenantId, t -> new ChainHead(t, 0, HashChain.GENESIS, Instant.EPOCH));
    }

    @Override
    public void append(List<ChainedRecord> records, ChainHead newHead) {
        rows.addAll(records);
        heads.put(newHead.tenantId(), newHead);
    }

    @Override
    public List<ChainedRecord> chainSlice(String tenantId, long afterSeq, int limit) {
        return tenant(tenantId).stream().filter(r -> r.seq() > afterSeq)
                .sorted(Comparator.comparingLong(ChainedRecord::seq)).limit(limit).toList();
    }

    @Override
    public List<ChainHead> heads() {
        return List.copyOf(heads.values());
    }

    @Override
    public List<UsageRecord> retrievedByRequests(String tenantId, Collection<String> requestIds) {
        return tenant(tenantId).stream().map(ChainedRecord::record)
                .filter(r -> r.type().equals("RETRIEVED") && requestIds.contains(r.requestId())).toList();
    }

    @Override
    public List<ChainedRecord> byDocument(String tenantId, String documentId, int limit) {
        return tenant(tenantId).stream().filter(r -> documentId.equals(r.record().documentId())).limit(limit).toList();
    }

    @Override
    public List<ChainedRecord> bySubject(String tenantId, String subjectId, int limit) {
        return tenant(tenantId).stream().filter(r -> subjectId.equals(r.record().subjectId())).limit(limit).toList();
    }

    @Override
    public List<ChainedRecord> byRequest(String tenantId, String requestId) {
        return tenant(tenantId).stream().filter(r -> requestId.equals(r.record().requestId())).toList();
    }

    @Override
    public int deleteOlderThan(Instant cutoff) {
        int before = rows.size();
        rows.removeIf(r -> r.record().occurredAt().isBefore(cutoff));
        return before - rows.size();
    }

    private List<ChainedRecord> tenant(String tenantId) {
        return rows.stream().filter(r -> r.record().tenantId().equals(tenantId)).toList();
    }
}
