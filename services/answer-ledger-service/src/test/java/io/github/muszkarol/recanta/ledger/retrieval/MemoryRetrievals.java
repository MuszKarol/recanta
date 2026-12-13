package io.github.muszkarol.recanta.ledger.retrieval;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public class MemoryRetrievals implements RetrievalStore {

    public final List<Retrieval> rows = new ArrayList<>();

    @Override
    public void record(List<Retrieval> retrievals) {
        for (Retrieval r : retrievals) {
            boolean known = rows.stream().anyMatch(x -> x.tenantId().equals(r.tenantId())
                    && x.requestId().equals(r.requestId()) && Objects.equals(x.chunkId(), r.chunkId()));
            if (!known) {
                rows.add(r);
            }
        }
    }

    @Override
    public List<Retrieval> byRequests(String tenantId, Collection<String> requestIds) {
        return rows.stream().filter(r -> r.tenantId().equals(tenantId) && requestIds.contains(r.requestId()))
                .toList();
    }

    @Override
    public int purgeBefore(Instant cutoff) {
        int before = rows.size();
        rows.removeIf(r -> r.retrievedAt().isBefore(cutoff));
        return before - rows.size();
    }
}
