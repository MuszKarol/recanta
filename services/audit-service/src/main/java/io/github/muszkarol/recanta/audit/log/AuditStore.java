package io.github.muszkarol.recanta.audit.log;

import io.github.muszkarol.recanta.audit.query.AuditFilter;
import java.util.List;
import java.util.Optional;

public interface AuditStore {

    /** Creates the head on first use and locks it until the transaction ends. */
    ChainHead lockHead(String tenantId);

    void append(List<ChainedEntry> entries, ChainHead newHead);

    boolean contains(String tenantId, String eventId);

    List<ChainHead> heads();

    /** Entries with seq greater than {@code afterSeq}, oldest first. */
    List<ChainedEntry> slice(String tenantId, long afterSeq, int limit);

    Optional<ChainedEntry> entry(String tenantId, long seq);

    /** Newest first. */
    List<ChainedEntry> search(String tenantId, AuditFilter filter, int limit);

    Optional<Anchor> lastAnchor(String tenantId);

    void saveAnchor(Anchor anchor);

    /** Newest first. */
    List<Anchor> anchors(String tenantId, int limit);
}
