package io.github.muszkarol.recanta.ledger.content;

import java.time.Instant;
import java.util.Optional;

public interface ContentStore {

    void insert(SealedContent content);

    /** Content that has not expired at {@code now}. */
    Optional<SealedContent> find(String tenantId, String answerId, Instant now);

    int purgeExpired(Instant now);
}
