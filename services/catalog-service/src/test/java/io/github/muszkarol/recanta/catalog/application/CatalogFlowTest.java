package io.github.muszkarol.recanta.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.catalog.adapter.out.authz.RelationsSpaceAccess;
import io.github.muszkarol.recanta.catalog.application.port.in.CreateSpaceCommand;
import io.github.muszkarol.recanta.catalog.domain.CatalogException;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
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

class CatalogFlowTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    private final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    private final InMemoryCatalog store = new InMemoryCatalog();
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final List<AuditEvent> audit = new ArrayList<>();
    private final RelationsSpaceAccess access = new RelationsSpaceAccess(relations);

    private final CatalogService catalog = new CatalogService(store, store, access, store, audit::add, clock);
    private final CurationPipelineService pipeline =
            new CurationPipelineService(store, store, store, store, store, clock, Duration.ofHours(72));
    private final ReviewService reviews = new ReviewService(store, store, store, access, store, audit::add, clock);
    private final RecallContainmentService containment =
            new RecallContainmentService(store, store, store, audit::add, clock);

    private final CallerContext owner = caller("owner-1");
    private final CallerContext steward = caller("steward-1");
    private KnowledgeSpace space;

    private static CallerContext caller(String subject) {
        return new CallerContext("acme", subject, null, "console", null, null, null, Set.of());
    }

    @BeforeEach
    void createSpace() {
        space = catalog.createSpace(owner, new CreateSpaceCommand("Product docs", Classification.INTERNAL, null, null,
                null, 365, false, Classification.INTERNAL));
        catalog.assignRole(owner, space.id(), "steward-1", "steward");
    }

    private void ingest(String docId, String versionId, int number, int suspicious) {
        pipeline.onUploaded(new DocumentUploaded("acme", space.id(), docId, versionId, number, "s3://raw/" + versionId,
                "application/pdf", "a".repeat(64), "editor-1", T0, "Pricing", List.of("pricing")));
        pipeline.onExtracted(new DocumentExtracted("acme", space.id(), docId, versionId, "s3://text/" + versionId,
                "pl", 1200, T0));
        pipeline.onPiiProcessed(new DocumentPiiProcessed("acme", docId, versionId, "s3://anon/" + versionId,
                Map.of("EMAIL", 2), 1, suspicious, T0));
    }

    @Test
    void lowRiskVersionIsApprovedAutomaticallyAndPublishedAfterIndexing() {
        ingest("doc_1", "ver_1", 1, 0);

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.APPROVED);
        assertThat(store.publishedTopics).containsExactly(Topics.DOCUMENT_APPROVED);

        catalog.publishIndexed("acme", "ver_1");

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.PUBLISHED);
        assertThat(store.documents.get("doc_1").activeVersionId()).isEqualTo("ver_1");
        assertThat(store.publishedTopics).endsWith(Topics.VERSION_PUBLISHED);
    }

    @Test
    void newVersionArchivesPreviousAndReportsIt() {
        ingest("doc_1", "ver_1", 1, 0);
        catalog.publishIndexed("acme", "ver_1");
        ingest("doc_1", "ver_2", 2, 0);
        catalog.publishIndexed("acme", "ver_2");

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.ARCHIVED);
        var published = (VersionPublished) store.publishedEvents.getLast().payload();
        assertThat(published.previousVersionId()).isEqualTo("ver_1");
    }

    @Test
    void suspiciousInstructionsWaitForStewardReview() {
        ingest("doc_1", "ver_1", 1, 1);

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.IN_REVIEW);
        List<ReviewTask> open = reviews.openTasks(steward);
        assertThat(open).hasSize(1);

        reviews.decide(steward, open.getFirst().id(), true, "checked", Classification.CONFIDENTIAL);

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.APPROVED);
        assertThat(store.versions.get("ver_1").classification()).isEqualTo(Classification.CONFIDENTIAL);
        var approved = (DocumentApproved) store.publishedEvents.getLast().payload();
        assertThat(approved.classification()).isEqualTo(Classification.CONFIDENTIAL.level());
        assertThat(approved.anonymizedObjectUri()).isEqualTo("s3://anon/ver_1");
        assertThat(approved.spaceId()).isEqualTo(space.id());
        assertThat(audit).extracting(AuditEvent::action).contains("review.approved");
    }

    @Test
    void viewerCannotReviewOrFreeze() {
        ingest("doc_1", "ver_1", 1, 1);
        catalog.assignRole(owner, space.id(), "viewer-1", "viewer");
        String taskId = store.tasks.keySet().iterator().next();

        assertThatThrownBy(() -> reviews.decide(caller("viewer-1"), taskId, true, null, null))
                .isInstanceOf(CatalogException.class);
        assertThatThrownBy(() -> catalog.setFrozen(caller("viewer-1"), space.id(), true, "test"))
                .isInstanceOf(CatalogException.class);
    }

    @Test
    void recallMarksVersionsRecalledSwitchesActiveVersionAndFreezesSpace() {
        ingest("doc_1", "ver_1", 1, 0);
        catalog.publishIndexed("acme", "ver_1");

        int changed = containment.apply(new KnowledgeRecalled("acme", "rcl_1", RecallType.LEAK, Severity.CRITICAL,
                List.of("doc_1"), List.of("ver_1"), List.of(), null, true, List.of(space.id()), "PESEL leaked", T0));

        assertThat(changed).isEqualTo(1);
        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.RECALLED);
        assertThat(store.versions.get("ver_1").recallId()).isEqualTo("rcl_1");
        assertThat(store.documents.get("doc_1").activeVersionId()).isNull();
        assertThat(store.spaces.get(space.id()).frozen()).isTrue();
        assertThat(store.publishedTopics).endsWith(Topics.SPACE_STATUS_CHANGED);
    }

    @Test
    void duplicateUploadEventIsIgnored() {
        ingest("doc_1", "ver_1", 1, 0);
        pipeline.onUploaded(new DocumentUploaded("acme", space.id(), "doc_1", "ver_1", 1, "s3://raw/ver_1",
                "application/pdf", "a".repeat(64), "editor-1", T0, "Pricing", List.of()));

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.APPROVED);
    }
}
