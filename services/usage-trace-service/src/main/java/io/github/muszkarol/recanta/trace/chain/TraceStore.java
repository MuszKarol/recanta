package io.github.muszkarol.recanta.trace.chain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface TraceStore {

    /** Locks the tenant's chain head for the current transaction, creating it at genesis if missing. */
    ChainHead lockHead(String tenantId);

    void append(List<ChainedRecord> records, ChainHead newHead);

    List<ChainedRecord> chainSlice(String tenantId, long afterSeq, int limit);

    List<ChainHead> heads();

    List<UsageRecord> retrievedByRequests(String tenantId, Collection<String> requestIds);

    List<ChainedRecord> byDocument(String tenantId, String documentId, int limit);

    List<ChainedRecord> bySubject(String tenantId, String subjectId, int limit);

    List<ChainedRecord> byRequest(String tenantId, String requestId);

    int deleteOlderThan(Instant cutoff);
}
