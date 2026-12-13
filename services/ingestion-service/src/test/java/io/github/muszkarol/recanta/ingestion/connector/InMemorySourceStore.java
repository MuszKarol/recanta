package io.github.muszkarol.recanta.ingestion.connector;

import io.github.muszkarol.recanta.ingestion.connector.SyncedItem.ItemState;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

class InMemorySourceStore implements SourceStore {

    final Map<String, Source> sources = new LinkedHashMap<>();
    final Map<String, Instant> leases = new LinkedHashMap<>();
    final Map<String, SyncedItem> items = new LinkedHashMap<>();
    final List<SyncRun> runs = new ArrayList<>();

    @Override
    public void save(Source source) {
        sources.put(source.id(), source);
    }

    @Override
    public Optional<Source> find(String tenantId, String id) {
        return Optional.ofNullable(sources.get(id)).filter(s -> s.tenantId().equals(tenantId));
    }

    @Override
    public List<Source> list(String tenantId) {
        return sources.values().stream().filter(s -> s.tenantId().equals(tenantId)).toList();
    }

    @Override
    public List<Source> claimDue(Instant now, Duration lease, int limit) {
        List<Source> due = sources.values().stream()
                .filter(s -> s.enabled() && !s.nextSyncAt().isAfter(now))
                .filter(s -> !leases.containsKey(s.id()) || leases.get(s.id()).isBefore(now))
                .sorted(Comparator.comparing(Source::nextSyncAt)).limit(limit).toList();
        for (Source s : due) {
            leases.put(s.id(), now.plus(lease));
            sources.put(s.id(), s.syncAt(now.plus(Duration.ofMinutes(s.intervalMinutes()))));
        }
        return due.stream().map(s -> sources.get(s.id())).toList();
    }

    @Override
    public void release(String sourceId) {
        leases.remove(sourceId);
    }

    @Override
    public Optional<SyncedItem> item(String sourceId, String externalId) {
        return Optional.ofNullable(items.get(sourceId + "|" + externalId));
    }

    @Override
    public List<SyncedItem> activeItems(String sourceId) {
        return items.values().stream().filter(i -> i.sourceId().equals(sourceId) && i.state() != ItemState.REMOVED)
                .toList();
    }

    @Override
    public void saveItem(SyncedItem item) {
        items.put(item.sourceId() + "|" + item.externalId(), item);
    }

    @Override
    public void finishRun(SyncRun run) {
        runs.add(run);
        Source s = sources.get(run.sourceId());
        sources.put(s.id(), new Source(s.id(), s.tenantId(), s.spaceId(), s.name(), s.connection(), s.kind(),
                s.scope(), s.ownerId(), s.intervalMinutes(), s.enabled(), s.nextSyncAt(), run.finishedAt(),
                run.status(), run.error() != null ? run.error() : s.enabled() ? null : s.lastError(), s.createdAt()));
    }

    @Override
    public void disable(String sourceId, String reason) {
        Source s = sources.get(sourceId);
        sources.put(sourceId, new Source(s.id(), s.tenantId(), s.spaceId(), s.name(), s.connection(), s.kind(),
                s.scope(), s.ownerId(), s.intervalMinutes(), false, s.nextSyncAt(), s.lastRunAt(), s.lastStatus(),
                reason, s.createdAt()));
    }

    @Override
    public List<SyncRun> runs(String tenantId, String sourceId, int limit) {
        return runs.reversed().stream().filter(r -> r.sourceId().equals(sourceId) && r.tenantId().equals(tenantId))
                .limit(limit).toList();
    }
}
