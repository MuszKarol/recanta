package io.github.muszkarol.recanta.ingestion.connector;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param failures the first item failures as {@code externalId: reason} */
public record SyncRun(
        String id,
        String sourceId,
        String tenantId,
        Instant startedAt,
        Instant finishedAt,
        RunStatus status,
        int created,
        int updated,
        int unchanged,
        int skipped,
        int removed,
        int failed,
        boolean truncated,
        @Nullable String error,
        List<String> failures) {

    public SyncRun {
        failures = List.copyOf(failures);
    }
}
