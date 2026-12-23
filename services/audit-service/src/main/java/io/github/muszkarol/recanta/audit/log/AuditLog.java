package io.github.muszkarol.recanta.audit.log;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import java.time.Clock;
import java.util.List;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Appends entries to the tenant's chain. The head row lock serializes writers of one tenant across pods, so the
 * order, and with it every hash, is fixed once committed.
 */
public class AuditLog {

    private final AuditStore store;
    private final Clock clock;

    public AuditLog(AuditStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public ChainedEntry append(AuditEntry entry) {
        ChainHead head = store.lockHead(entry.tenantId());
        long seq = head.lastSeq() + 1;
        String hash = HashChain.link(head.lastHash(), entry.canonical());
        ChainedEntry chained = new ChainedEntry(entry, seq, clock.instant(), head.lastHash(), hash);
        store.append(List.of(chained), new ChainHead(entry.tenantId(), seq, hash, chained.recordedAt()));
        return chained;
    }
}
