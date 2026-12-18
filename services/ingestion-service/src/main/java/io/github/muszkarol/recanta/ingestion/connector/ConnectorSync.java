package io.github.muszkarol.recanta.ingestion.connector;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.tenancy.TenantScope;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.Listing;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.RemoteContent;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.RemoteItem;
import io.github.muszkarol.recanta.ingestion.connector.SyncedItem.ItemState;
import io.github.muszkarol.recanta.ingestion.upload.IngestionException;
import io.github.muszkarol.recanta.ingestion.upload.Upload;
import io.github.muszkarol.recanta.ingestion.upload.UploadService.UploadRequest;
import io.github.muszkarol.recanta.ingestion.upload.UploadService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mirrors sources into their spaces. New remote items become documents, changed ones new versions, through the same
 * upload path as a person would use, acting as the source owner so the editor check still applies. Items that
 * disappear are only marked: retiring knowledge is a recall decision for a person.
 */
public class ConnectorSync {

    private static final Logger log = LoggerFactory.getLogger(ConnectorSync.class);
    private static final int MAX_FAILURES = 20;

    private final SourceStore store;
    private final Map<ConnectorKind, SourceConnector> connectors;
    private final UploadService uploads;
    private final AuditClient audit;
    private final ConnectorProperties props;
    private final Clock clock;

    public ConnectorSync(SourceStore store, List<SourceConnector> connectors, UploadService uploads,
            AuditClient audit, ConnectorProperties props, Clock clock) {
        this.store = store;
        this.connectors = Map.copyOf(connectors.stream()
                .collect(Collectors.toMap(SourceConnector::kind, c -> c)));
        this.uploads = uploads;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    /** Syncs due sources one after another and returns how many were taken. */
    public int runDue(int limit) {
        List<Source> due = store.claimDue(clock.instant(), props.lease(), limit);
        for (Source source : due) {
            try {
                sync(source);
            } catch (RuntimeException e) {
                log.error("Sync of source {} failed", source.id(), e);
            } finally {
                store.release(source.id());
            }
        }
        return due.size();
    }

    SyncRun sync(Source source) {
        try (var _ = TenantScope.bind(source.tenantId())) {
            return new Run(source).execute();
        }
    }

    private final class Run {

        private final Source source;
        private final Instant startedAt = clock.instant();
        private final String origin;
        private int created;
        private int updated;
        private int unchanged;
        private int skipped;
        private int removed;
        private int failed;
        private final List<String> failures = new ArrayList<>();

        Run(Source source) {
            this.source = source;
            this.origin = "connector:" + source.id();
        }

        SyncRun execute() {
            Connection connection = props.connections().get(source.connection());
            SourceConnector connector = connectors.get(source.kind());
            if (connection == null || connector == null || connection.kind() != source.kind()
                    || !connection.allows(source.tenantId())) {
                store.disable(source.id(), "Connection is no longer available: " + source.connection());
                return finish(RunStatus.FAILED, false, "Connection is no longer available: " + source.connection());
            }
            Listing listing;
            try {
                listing = connector.list(source.connection(), connection, source.scope(), props.maxItemsPerRun());
            } catch (ConnectorException e) {
                return finish(RunStatus.FAILED, false, "Listing failed: " + e.getMessage());
            }
            CallerContext owner = new CallerContext(source.tenantId(), source.ownerId(), null, origin, null, null,
                    null, Set.of());
            for (RemoteItem item : listing.items()) {
                if (!syncItem(connector, connection, owner, item)) {
                    String reason = "Owner " + source.ownerId() + " is no longer an editor of " + source.spaceId();
                    store.disable(source.id(), reason);
                    return finish(RunStatus.FAILED, listing.truncated(), reason);
                }
            }
            if (!listing.truncated()) {
                markRemoved(listing.items());
            }
            boolean nothingSynced = created + updated + unchanged + skipped == 0;
            RunStatus status = failed > 0 && nothingSynced ? RunStatus.FAILED
                    : failed > 0 || listing.truncated() ? RunStatus.PARTIAL
                    : RunStatus.SUCCEEDED;
            return finish(status, listing.truncated(), null);
        }

        /** Returns false when the owner lost the right to write to the space, which ends the run. */
        private boolean syncItem(SourceConnector connector, Connection connection, CallerContext owner,
                RemoteItem item) {
            Optional<SyncedItem> known = store.item(source.id(), item.externalId());
            @Nullable String documentId = known.map(SyncedItem::documentId).orElse(null);
            if (known.isPresent() && known.get().state() != ItemState.REMOVED
                    && known.get().fingerprint().equals(item.fingerprint())) {
                unchanged++;
                return true;
            }
            if (item.sizeBytes() > props.maxItemBytes()) {
                remember(item, documentId, ItemState.SKIPPED, "Larger than " + props.maxItemBytes() + " bytes");
                skipped++;
                return true;
            }
            try {
                RemoteContent content = connector.fetch(source.connection(), connection, source.scope(), item);
                var request = new UploadRequest(content.filename(), content.content(), content.title(), List.of(),
                        origin);
                if (documentId == null) {
                    Upload upload = uploads.newDocument(owner, source.spaceId(), request);
                    documentId = upload.documentId();
                    created++;
                } else {
                    uploads.newVersion(owner, documentId, request);
                    updated++;
                }
                remember(item, documentId, ItemState.ACTIVE, null);
            } catch (IngestionException e) {
                switch (e.reason()) {
                    case FORBIDDEN -> {
                        return false;
                    }
                    case UNCHANGED -> {
                        remember(item, documentId, ItemState.ACTIVE, null);
                        unchanged++;
                    }
                    case UNSUPPORTED_TYPE, EMPTY, INVALID -> {
                        remember(item, documentId, ItemState.SKIPPED, e.getMessage());
                        skipped++;
                    }
                    case NOT_FOUND -> fail(item, e.getMessage());
                }
            } catch (RuntimeException e) {
                fail(item, e.getMessage());
            }
            return true;
        }

        private void markRemoved(List<RemoteItem> listed) {
            Set<String> present = new HashSet<>();
            listed.forEach(i -> present.add(i.externalId()));
            for (SyncedItem item : store.activeItems(source.id())) {
                if (present.contains(item.externalId())) {
                    continue;
                }
                store.saveItem(new SyncedItem(item.sourceId(), item.externalId(), item.documentId(),
                        item.fingerprint(), ItemState.REMOVED, "No longer in the source", clock.instant()));
                removed++;
                if (item.documentId() != null) {
                    audit.record(new AuditEvent(clock.instant(), source.tenantId(), "SYSTEM", origin,
                            "connector.item.removed", "document", item.documentId(), "FLAGGED", null,
                            Map.of("source", source.id(), "externalId", item.externalId())));
                }
            }
        }

        private void remember(RemoteItem item, @Nullable String documentId, ItemState state, @Nullable String note) {
            store.saveItem(new SyncedItem(source.id(), item.externalId(), documentId, item.fingerprint(), state, note,
                    clock.instant()));
        }

        private void fail(RemoteItem item, @Nullable String reason) {
            failed++;
            if (failures.size() < MAX_FAILURES) {
                failures.add(item.externalId() + ": " + (reason == null ? "unknown error" : reason));
            }
        }

        private SyncRun finish(RunStatus status, boolean truncated, @Nullable String error) {
            Instant finishedAt = clock.instant();
            var run = new SyncRun(Ids.newId("run", finishedAt), source.id(), source.tenantId(), startedAt,
                    finishedAt, status, created, updated, unchanged, skipped, removed, failed, truncated, error,
                    failures);
            store.finishRun(run);
            audit.record(new AuditEvent(finishedAt, source.tenantId(), "SYSTEM", origin, "connector.sync.completed",
                    "connector_source", source.id(), status.name(), null, Map.of(
                            "created", String.valueOf(created), "updated", String.valueOf(updated),
                            "removed", String.valueOf(removed), "failed", String.valueOf(failed))));
            log.info("Source {} synced: {} created, {} updated, {} unchanged, {} skipped, {} removed, {} failed",
                    source.id(), created, updated, unchanged, skipped, removed, failed);
            return run;
        }
    }
}
