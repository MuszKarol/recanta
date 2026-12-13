package io.github.muszkarol.recanta.ledger.retrieval;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface RetrievalStore {

    void record(List<Retrieval> retrievals);

    List<Retrieval> byRequests(String tenantId, Collection<String> requestIds);

    int purgeBefore(Instant cutoff);
}
