package io.github.muszkarol.recanta.audit.log;

import io.github.muszkarol.recanta.audit.query.AuditFilter;
import io.github.muszkarol.recanta.commons.hash.HashChain;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryAuditStore implements AuditStore {

    public final Map<String, ChainHead> heads = new HashMap<>();
    public final List<ChainedEntry> entries = new ArrayList<>();
    public final List<Anchor> anchors = new ArrayList<>();

    @Override
    public ChainHead lockHead(String tenantId) {
        return heads.computeIfAbsent(tenantId, t -> new ChainHead(t, 0, HashChain.GENESIS, Instant.EPOCH));
    }

    @Override
    public void append(List<ChainedEntry> added, ChainHead newHead) {
        entries.addAll(added);
        heads.put(newHead.tenantId(), newHead);
    }

    @Override
    public boolean contains(String tenantId, String eventId) {
        return entries.stream().anyMatch(e -> e.entry().tenantId().equals(tenantId)
                && e.entry().eventId().equals(eventId));
    }

    @Override
    public List<ChainHead> heads() {
        return List.copyOf(heads.values());
    }

    @Override
    public List<ChainedEntry> slice(String tenantId, long afterSeq, int limit) {
        return entries.stream().filter(e -> e.entry().tenantId().equals(tenantId) && e.seq() > afterSeq)
                .sorted(Comparator.comparingLong(ChainedEntry::seq)).limit(limit).toList();
    }

    @Override
    public Optional<ChainedEntry> entry(String tenantId, long seq) {
        return entries.stream().filter(e -> e.entry().tenantId().equals(tenantId) && e.seq() == seq).findFirst();
    }

    @Override
    public List<ChainedEntry> search(String tenantId, AuditFilter f, int limit) {
        return entries.stream().filter(e -> e.entry().tenantId().equals(tenantId))
                .filter(e -> f.actorId() == null || f.actorId().equals(e.entry().actorId()))
                .filter(e -> f.actionPrefix() == null || e.entry().action().startsWith(f.actionPrefix()))
                .filter(e -> f.beforeSeq() == null || e.seq() < f.beforeSeq())
                .sorted(Comparator.comparingLong(ChainedEntry::seq).reversed()).limit(limit).toList();
    }

    @Override
    public Optional<Anchor> lastAnchor(String tenantId) {
        return anchors(tenantId, 1).stream().findFirst();
    }

    @Override
    public void saveAnchor(Anchor anchor) {
        anchors.add(anchor);
    }

    @Override
    public List<Anchor> anchors(String tenantId, int limit) {
        return anchors.stream().filter(a -> a.tenantId().equals(tenantId))
                .sorted(Comparator.comparingLong(Anchor::lastSeq).reversed()).limit(limit).toList();
    }

    /** Replaces an entry as someone with database access could. */
    public void overwrite(long seq, ChainedEntry replacement) {
        entries.replaceAll(e -> e.seq() == seq ? replacement : e);
    }
}
