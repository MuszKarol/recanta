package io.github.muszkarol.recanta.ingestion.connector;

import static io.github.muszkarol.recanta.commons.authz.RelationTuple.space;
import static io.github.muszkarol.recanta.commons.authz.RelationTuple.user;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.ingestion.IngestionProperties;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import io.github.muszkarol.recanta.ingestion.connector.SyncedItem.ItemState;
import io.github.muszkarol.recanta.ingestion.upload.ContentInspector;
import io.github.muszkarol.recanta.ingestion.upload.InMemoryUploadStore;
import io.github.muszkarol.recanta.ingestion.upload.UploadService;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConnectorSyncTest {

    private static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");

    private final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    private final InMemorySourceStore store = new InMemorySourceStore();
    private final InMemoryUploadStore uploadStore = new InMemoryUploadStore();
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final List<AuditEvent> audit = new ArrayList<>();
    private final FakeConnector remote = new FakeConnector();
    private final ConnectorProperties props = new ConnectorProperties(Map.of("files", new Connection(
            ConnectorKind.S3, URI.create("http://minio:9000"), null, "docs", null, null, Set.of("acme"))),
            3, 1000L, null, null);
    private final UploadService uploads = new UploadService(uploadStore, new InMemoryObjectStorage(), relations,
            new ContentInspector(), (topic, e) -> events.add(e), audit::add, new IngestionProperties(null, null),
            clock);
    private final ConnectorSync sync = new ConnectorSync(store, List.of(remote), uploads, audit::add, props, clock);

    private final Source source = new Source("src_1", "acme", "spc_1", "Policies", "files", ConnectorKind.S3,
            "policies/", "owner-1", 60, true, T0, null, null, null, T0);

    @BeforeEach
    void setUp() {
        relations.write(List.of(RelationTuple.of(user("owner-1"), "editor", space("spc_1"))));
        store.save(source);
    }

    @Test
    void newFilesBecomeDocumentsUploadedOnBehalfOfTheOwner() {
        remote.put("returns.txt", "Returns within 30 days.");
        remote.put("shipping.txt", "Shipping takes 2 days.");

        SyncRun run = sync.sync(source);

        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(run.created()).isEqualTo(2);
        assertThat(events).extracting(e -> ((DocumentUploaded) e.payload()).uploadedBy()).containsOnly("owner-1");
        assertThat(audit).filteredOn(a -> a.action().equals("document.uploaded"))
                .allMatch(a -> a.attributes().get("origin").equals("connector:src_1"));
        assertThat(store.item("src_1", "returns.txt")).hasValueSatisfying(i -> {
            assertThat(i.state()).isEqualTo(ItemState.ACTIVE);
            assertThat(i.documentId()).startsWith("doc_");
        });
    }

    @Test
    void changedFilesBecomeNewVersionsAndUnchangedOnesAreNotFetched() {
        remote.put("returns.txt", "Returns within 30 days.");
        remote.put("shipping.txt", "Shipping takes 2 days.");
        sync.sync(source);
        remote.fetched.clear();

        remote.put("returns.txt", "Returns within 14 days.");
        SyncRun run = sync.sync(source);

        assertThat(run.updated()).isEqualTo(1);
        assertThat(run.unchanged()).isEqualTo(1);
        assertThat(remote.fetched).containsExactly("returns.txt");
        var last = (DocumentUploaded) events.getLast().payload();
        assertThat(last.versionNumber()).isEqualTo(2);
        assertThat(last.documentId()).isEqualTo(store.item("src_1", "returns.txt").orElseThrow().documentId());
    }

    @Test
    void aNewFingerprintWithIdenticalContentCountsAsUnchanged() {
        remote.put("returns.txt", "same");
        sync.sync(source);

        remote.put("returns.txt", "same");
        SyncRun run = sync.sync(source);

        assertThat(run.unchanged()).isEqualTo(1);
        assertThat(events).hasSize(1);
        assertThat(store.item("src_1", "returns.txt").orElseThrow().fingerprint()).isEqualTo("v2");
    }

    @Test
    void removedFilesAreFlaggedForAPersonAndNotDeleted() {
        remote.put("returns.txt", "Returns within 30 days.");
        sync.sync(source);

        remote.files.remove("returns.txt");
        SyncRun run = sync.sync(source);

        assertThat(run.removed()).isEqualTo(1);
        assertThat(store.item("src_1", "returns.txt").orElseThrow().state()).isEqualTo(ItemState.REMOVED);
        assertThat(audit).anyMatch(a -> a.action().equals("connector.item.removed") && a.decision().equals("FLAGGED"));

        remote.put("returns.txt", "Returns within 30 days.");
        SyncRun back = sync.sync(source);
        assertThat(back.unchanged()).isEqualTo(1);
        assertThat(store.item("src_1", "returns.txt").orElseThrow().state()).isEqualTo(ItemState.ACTIVE);
    }

    @Test
    void unsupportedAndOversizedFilesAreSkippedUntilTheyChange() {
        remote.put("archive.zip", "PK\u0003\u0004binary");
        remote.putSized("huge.txt", "big", 5000);

        SyncRun run = sync.sync(source);
        remote.fetched.clear();
        SyncRun again = sync.sync(source);

        assertThat(run.skipped()).isEqualTo(2);
        assertThat(run.status()).isEqualTo(RunStatus.SUCCEEDED);
        assertThat(again.unchanged()).isEqualTo(2);
        assertThat(remote.fetched).isEmpty();
        assertThat(store.item("src_1", "huge.txt").orElseThrow().note()).contains("Larger than");
    }

    @Test
    void failedItemsAreRetriedOnTheNextRun() {
        remote.put("returns.txt", "Returns within 30 days.");
        remote.put("shipping.txt", "Shipping takes 2 days.");
        remote.broken.add("shipping.txt");

        SyncRun run = sync.sync(source);
        remote.broken.clear();
        SyncRun retry = sync.sync(source);

        assertThat(run.status()).isEqualTo(RunStatus.PARTIAL);
        assertThat(run.failures()).containsExactly("shipping.txt: read timed out");
        assertThat(retry.created()).isEqualTo(1);
        assertThat(retry.status()).isEqualTo(RunStatus.SUCCEEDED);
    }

    @Test
    void aTruncatedListingSyncsInPartAndDoesNotDetectRemovals() {
        remote.put("a.txt", "a");
        sync.sync(source);
        remote.files.clear();
        for (String name : List.of("b.txt", "c.txt", "d.txt", "e.txt")) {
            remote.put(name, name);
        }

        SyncRun run = sync.sync(source);

        assertThat(run.truncated()).isTrue();
        assertThat(run.status()).isEqualTo(RunStatus.PARTIAL);
        assertThat(run.created()).isEqualTo(3);
        assertThat(run.removed()).isZero();
    }

    @Test
    void anOwnerWhoLostTheEditorRoleStopsTheSource() {
        remote.put("returns.txt", "Returns within 30 days.");
        relations.delete(List.of(RelationTuple.of(user("owner-1"), "editor", space("spc_1"))));

        SyncRun run = sync.sync(source);

        assertThat(run.status()).isEqualTo(RunStatus.FAILED);
        assertThat(events).isEmpty();
        Source stopped = store.sources.get("src_1");
        assertThat(stopped.enabled()).isFalse();
        assertThat(stopped.lastError()).contains("no longer an editor");
    }

    @Test
    void aListingFailureFailsTheRunButKeepsTheSource() {
        remote.listingFails = true;

        SyncRun run = sync.sync(source);

        assertThat(run.status()).isEqualTo(RunStatus.FAILED);
        assertThat(run.error()).contains("bucket unreachable");
        assertThat(store.sources.get("src_1").enabled()).isTrue();
    }

    @Test
    void aConnectionWithdrawnFromTheTenantDisablesTheSource() {
        var other = new Source("src_2", "globex", "spc_9", "Other", "files", ConnectorKind.S3, "", "owner-9", 60,
                true, T0, null, null, null, T0);
        store.save(other);

        SyncRun run = sync.sync(other);

        assertThat(run.status()).isEqualTo(RunStatus.FAILED);
        assertThat(store.sources.get("src_2").enabled()).isFalse();
    }

    @Test
    void runDueTakesOnlyDueSourcesAndReleasesTheirLease() {
        store.save(new Source("src_3", "acme", "spc_1", "Later", "files", ConnectorKind.S3, "later/", "owner-1", 60,
                true, T0.plus(Duration.ofHours(1)), null, null, null, T0));
        remote.put("a.txt", "a");

        int taken = sync.runDue(10);

        assertThat(taken).isEqualTo(1);
        assertThat(store.leases).isEmpty();
        assertThat(store.sources.get("src_1").nextSyncAt()).isEqualTo(T0.plus(Duration.ofMinutes(60)));
        assertThat(store.sources.get("src_1").lastStatus()).isEqualTo(RunStatus.SUCCEEDED);
    }
}
