package io.github.muszkarol.recanta.ledger.content;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public class MemoryContents implements ContentStore {

    public final Map<String, SealedContent> rows = new LinkedHashMap<>();

    @Override
    public void insert(SealedContent content) {
        rows.putIfAbsent(content.answerId(), content);
    }

    @Override
    public Optional<SealedContent> find(String tenantId, String answerId, Instant now) {
        return Optional.ofNullable(rows.get(answerId))
                .filter(c -> c.tenantId().equals(tenantId) && c.expiresAt().isAfter(now));
    }

    @Override
    public int purgeExpired(Instant now) {
        int before = rows.size();
        rows.values().removeIf(c -> !c.expiresAt().isAfter(now));
        return before - rows.size();
    }
}
