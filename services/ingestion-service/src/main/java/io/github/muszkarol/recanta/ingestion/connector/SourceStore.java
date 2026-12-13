package io.github.muszkarol.recanta.ingestion.connector;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SourceStore {

    void save(Source source);

    Optional<Source> find(String tenantId, String id);

    List<Source> list(String tenantId);

    /**
     * Takes due, enabled sources that no other replica holds: sets their lease and moves their next sync time by
     * their interval, so a crashed run is retried after the lease expires.
     */
    List<Source> claimDue(Instant now, Duration lease, int limit);

    void release(String sourceId);

    Optional<SyncedItem> item(String sourceId, String externalId);

    List<SyncedItem> activeItems(String sourceId);

    void saveItem(SyncedItem item);

    /** Records a finished run and copies its outcome onto the source. */
    void finishRun(SyncRun run);

    /** Stops scheduling a source that can no longer sync, keeping the reason. */
    void disable(String sourceId, String reason);

    List<SyncRun> runs(String tenantId, String sourceId, int limit);
}
