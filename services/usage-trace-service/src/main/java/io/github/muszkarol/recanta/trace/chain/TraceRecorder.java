package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Appends rows to the tenant's hash chain. The head row lock serializes writers of one tenant across pods,
 * so the order, and with it every hash, is deterministic.
 */
public class TraceRecorder {

    private final TraceStore store;
    private final Clock clock;

    public TraceRecorder(TraceStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<ChainedRecord> append(String tenantId, List<UsageRecord> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        ChainHead head = store.lockHead(tenantId);
        long seq = head.lastSeq();
        String previous = head.lastHash();
        List<ChainedRecord> chained = new ArrayList<>(records.size());
        for (UsageRecord record : records) {
            if (!record.tenantId().equals(tenantId)) {
                throw new IllegalArgumentException("Record of tenant " + record.tenantId() + " in chain " + tenantId);
            }
            String hash = HashChain.link(previous, record.canonical());
            chained.add(new ChainedRecord(record, ++seq, previous, hash));
            previous = hash;
        }
        store.append(chained, new ChainHead(tenantId, seq, previous, clock.instant()));
        return chained;
    }
}
