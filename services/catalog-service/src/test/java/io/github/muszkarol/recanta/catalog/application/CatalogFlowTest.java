package io.github.muszkarol.recanta.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.catalog.adapter.out.authz.RelationsSpaceAccess;
import io.github.muszkarol.recanta.catalog.application.port.in.CreateSpaceCommand;
import io.github.muszkarol.recanta.catalog.domain.CatalogException;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentScreened;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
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
    private final CatalogReviews reviewQueue = new CatalogReviews(store, clock);

    private final CatalogService catalog = new CatalogService(store, store, access, store, audit::add, clock);
    private final CurationPipelineService pipeline =
            new CurationPipelineService(store, store, store, store, store, clock, Duration.ofHours(72), reviewQueue,
                    false, 50);
    private final CurationPipelineService screening =
            new CurationPipelineService(store, store, store, store, store, clock, Duration.ofHours(72), reviewQueue,
                    true, 50);
    private final ReviewService reviews =
            new ReviewService(store, store, store, access, store, audit::add, clock, reviewQueue);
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
        ingest(pipeline, docId, versionId, number, suspicious);
    }

    private void ingest(CurationPipelineService target, String docId, String versionId, int number,
            int suspicious) {
        target.onUploaded(new DocumentUploaded("acme", space.id(), docId, versionId, number, "s3://raw/" + versionId,
                "application/pdf", "a".repeat(64), "editor-1", T0, "Pricing", List.of("pricing")));
        target.onExtracted(new DocumentExtracted("acme", space.id(), docId, versionId, "s3://text/" + versionId,
                "pl", 1200, T0, false, 3, 0, Map.of()));
        target.onCleaned(new DocumentCleaned("acme", space.id(), docId, versionId, "s3://clean/" + versionId, "pl",
                1180, 95, List.of("OCR"), null, false, T0));
        target.onPiiProcessed(new DocumentPiiProcessed("acme", docId, versionId, "s3://anon/" + versionId,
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

    private void ingestCleaned(String docId, String versionId, int quality, List<String> issues,
            String duplicateOf, boolean exact) {
        pipeline.onUploaded(new DocumentUploaded("acme", space.id(), docId, versionId, 1, "s3://raw/" + versionId,
                "application/pdf", "a".repeat(64), "editor-1", T0, "Pricing", List.of()));
        pipeline.onExtracted(new DocumentExtracted("acme", space.id(), docId, versionId, "s3://text/" + versionId,
                "pl", 1200, T0, false, 3, 0, Map.of()));
        pipeline.onCleaned(new DocumentCleaned("acme", space.id(), docId, versionId, "s3://clean/" + versionId, "pl",
                1180, quality, issues, duplicateOf, exact, T0));
        pipeline.onPiiProcessed(new DocumentPiiProcessed("acme", docId, versionId, "s3://anon/" + versionId,
                Map.of(), 0, 0, T0));
    }

    @Test
    void poorTextAndDuplicatesGoToAPersonWithWhatCleaningFound() {
        ingestCleaned("doc_1", "ver_1", 30, List.of("LOW_LETTER_RATIO", "TOO_SHORT"), null, false);
        ingestCleaned("doc_2", "ver_2", 90, List.of(), "ver_0", true);
        ingestCleaned("doc_3", "ver_3", 50, List.of("NOISY_TEXT"), null, false);

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.IN_REVIEW);
        assertThat(store.versions.get("ver_2").status()).isEqualTo(VersionStatus.IN_REVIEW);
        assertThat(store.versions.get("ver_3").status()).isEqualTo(VersionStatus.APPROVED);
        List<ReviewRequested> requested = published(ReviewRequested.class);
        assertThat(requested.get(0).details()).containsEntry("qualityScore", "30")
                .containsEntry("qualityIssues", "LOW_LETTER_RATIO, TOO_SHORT").doesNotContainKey("duplicateOf");
        assertThat(requested.get(1).details()).containsEntry("qualityScore", "90")
                .containsEntry("duplicateOf", "ver_0").containsEntry("exactDuplicate", "true");
        assertThat(catalog.document(steward, "doc_2").spaceName()).isEqualTo("Product docs");
        assertThat(catalog.document(steward, "doc_2").cleanings()).singleElement()
                .satisfies(c -> assertThat(c.duplicateOf()).isEqualTo("ver_0"));
    }

    @Test
    void cleanedVersionKeepsItsCleanArtifact() {
        pipeline.onUploaded(new DocumentUploaded("acme", space.id(), "doc_1", "ver_1", 1, "s3://raw/ver_1",
                "application/pdf", "a".repeat(64), "editor-1", T0, "Pricing", List.of()));
        pipeline.onExtracted(new DocumentExtracted("acme", space.id(), "doc_1", "ver_1", "s3://text/ver_1", "pl", 1200,
                T0, false, 3, 0, Map.of()));
        pipeline.onCleaned(new DocumentCleaned("acme", space.id(), "doc_1", "ver_1", "s3://clean/ver_1", "pl", 1180,
                80, List.of("NOISY_TEXT"), "ver_0", false, T0));

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.CLEANED);
        assertThat(store.artifacts).containsEntry("ver_1/CLEAN", "s3://clean/ver_1");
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

    private <T> List<T> published(Class<T> type) {
        return store.publishedEvents.stream().map(e -> e.payload()).filter(type::isInstance).map(type::cast).toList();
    }

    private ReviewDecisionMade decision(String taskId, String reviewer, boolean approve, Integer classification) {
        return new ReviewDecisionMade("acme", "rev_1", ReviewKind.DOCUMENT_VERSION, taskId, reviewer, approve,
                approve ? null : "outdated", classification, List.of(), T0);
    }

    @Test
    void asksTheReviewQueueAndAppliesItsDecision() {
        ingest("doc_1", "ver_1", 1, 1);
        String taskId = store.tasks.keySet().iterator().next();

        ReviewRequested requested = published(ReviewRequested.class).getFirst();
        assertThat(requested.subjectId()).isEqualTo(taskId);
        assertThat(requested.title()).isEqualTo("Pricing v1");
        assertThat(requested.spaceIds()).containsExactly(space.id());
        assertThat(requested.submittedBy()).isEqualTo("editor-1");
        assertThat(requested.eligibleReviewers()).containsExactly(CatalogReviews.STEWARD);
        assertThat(requested.details()).containsEntry("suspiciousInstructions", "1");

        reviews.onDecision(decision(taskId, "steward-1", true, Classification.CONFIDENTIAL.level()));

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.APPROVED);
        assertThat(store.versions.get("ver_1").classification()).isEqualTo(Classification.CONFIDENTIAL);
        ReviewStateChanged state = published(ReviewStateChanged.class).getLast();
        assertThat(state.status()).isEqualTo(ReviewStatus.APPROVED);
        assertThat(state.approvedBy()).containsExactly("steward-1");
        assertThat(store.publishedTopics).endsWith(Topics.DOCUMENT_APPROVED);
    }

    @Test
    void reportsADecisionItsRulesRefuse() {
        ingest("doc_1", "ver_1", 1, 1);
        String taskId = store.tasks.keySet().iterator().next();
        catalog.assignRole(owner, space.id(), "viewer-1", "viewer");

        reviews.onDecision(decision(taskId, "viewer-1", false, null));

        ReviewStateChanged state = published(ReviewStateChanged.class).getLast();
        assertThat(state.status()).isEqualTo(ReviewStatus.OPEN);
        assertThat(state.refusedReviewerId()).isEqualTo("viewer-1");
        assertThat(state.refusedReason()).startsWith("Steward role required");
        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.IN_REVIEW);
        assertThat(store.tasks.get(taskId).decisions()).isEmpty();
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

    private static DocumentScreened screened(String versionId, boolean complete, Map<String, Integer> residual,
            Integer suggested) {
        return new DocumentScreened("acme", "doc_1", versionId, "s3://anon/" + versionId, 0, complete,
                complete ? null : "Second PII pass failed: down", residual, List.of(), "Cennik usług.",
                List.of("cennik"), "pl", suggested, T0);
    }

    @Test
    void withScreeningTheVersionWaitsForTheStewardAgentAndKeepsItsSuggestions() {
        ingest(screening, "doc_1", "ver_1", 1, 0);

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.PII_PROCESSED);
        assertThat(store.publishedTopics).isEmpty();

        screening.onScreened(screened("ver_1", true, Map.of(), 1));
        screening.onScreened(screened("ver_1", true, Map.of(), 1));

        assertThat(store.versions.get("ver_1").status()).isEqualTo(VersionStatus.APPROVED);
        assertThat(store.publishedTopics).containsExactly(Topics.DOCUMENT_APPROVED);
        assertThat(catalog.document(owner, "doc_1").screenings()).singleElement().satisfies(v -> {
            assertThat(v.summary()).isEqualTo("Cennik usług.");
            assertThat(v.suggestedClassification()).isEqualTo(Classification.INTERNAL);
        });
    }

    @Test
    void residualDataAFailedPassOrAHigherClassificationNeedAHuman() {
        ingest(screening, "doc_1", "ver_1", 1, 0);
        ingest(screening, "doc_1", "ver_2", 2, 0);
        ingest(screening, "doc_1", "ver_3", 3, 0);

        screening.onScreened(screened("ver_1", true, Map.of("PERSON", 2), 1));
        screening.onScreened(screened("ver_2", false, Map.of(), null));
        screening.onScreened(screened("ver_3", true, Map.of(), 3));

        assertThat(store.versions.values()).extracting(DocumentVersion::status).containsOnly(VersionStatus.IN_REVIEW);
        assertThat(store.publishedEvents).extracting(EventEnvelope::payload)
                .filteredOn(ReviewRequested.class::isInstance).map(ReviewRequested.class::cast)
                .extracting(r -> r.details().get("residualPii"), r -> r.details().get("screened"),
                        r -> r.details().get("suggestedClassification"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple("2", "true", "INTERNAL"),
                        org.assertj.core.groups.Tuple.tuple("0", "false", null),
                        org.assertj.core.groups.Tuple.tuple("0", "true", "RESTRICTED"));
    }
}
