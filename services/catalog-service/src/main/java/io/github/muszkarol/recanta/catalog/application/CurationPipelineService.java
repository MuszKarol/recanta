package io.github.muszkarol.recanta.catalog.application;

import io.github.muszkarol.recanta.catalog.application.port.out.ArtifactRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.DocumentRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.ReviewTaskRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceRepository;
import io.github.muszkarol.recanta.catalog.domain.ArtifactType;
import io.github.muszkarol.recanta.catalog.domain.CatalogException;
import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.catalog.domain.VersionCleaning;
import io.github.muszkarol.recanta.catalog.domain.VersionScreening;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentScreened;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Applies curation pipeline events to the catalog and decides between automatic approval and review. */
@Transactional
public class CurationPipelineService {

    private final SpaceRepository spaces;
    private final DocumentRepository documents;
    private final ReviewTaskRepository reviews;
    private final ArtifactRepository artifacts;
    private final DomainEventPublisher events;
    private final Clock clock;
    private final Duration reviewSla;
    private final boolean screening;
    private final int minQuality;
    private final CatalogReviews reviewQueue;

    /**
     * @param screening  wait for the steward agent's {@link DocumentScreened} before deciding on review
     * @param minQuality cleaning quality score below which a person reviews the version
     */
    public CurationPipelineService(SpaceRepository spaces, DocumentRepository documents, ReviewTaskRepository reviews,
            ArtifactRepository artifacts, DomainEventPublisher events, Clock clock, Duration reviewSla,
            CatalogReviews reviewQueue, boolean screening, int minQuality) {
        this.spaces = spaces;
        this.documents = documents;
        this.reviews = reviews;
        this.artifacts = artifacts;
        this.events = events;
        this.clock = clock;
        this.reviewSla = reviewSla;
        this.reviewQueue = reviewQueue;
        this.screening = screening;
        this.minQuality = minQuality;
    }

    public void onUploaded(DocumentUploaded e) {
        KnowledgeSpace space = spaces.findSpace(e.tenantId(), e.spaceId())
                .orElseThrow(() -> CatalogException.notFound("Space", e.spaceId()));
        if (documents.findVersion(e.tenantId(), e.versionId()).isPresent()) {
            return;
        }
        if (documents.findDocument(e.tenantId(), e.documentId()).isEmpty()) {
            documents.save(new Document(e.documentId(), e.tenantId(), e.spaceId(), e.title(), e.rawObjectUri(), e.tags(), null,
                    e.uploadedAt()));
        }
        documents.saveVersion(new DocumentVersion(e.versionId(), e.tenantId(), e.documentId(), e.versionNumber(),
                e.sha256(), VersionStatus.UPLOADED, space.defaultClassification(), e.uploadedBy(), e.uploadedAt(),
                e.uploadedAt(), null, null));
        artifacts.save(e.tenantId(), e.versionId(), ArtifactType.RAW, e.rawObjectUri());
    }

    public void onExtracted(DocumentExtracted e) {
        DocumentVersion version = requireVersion(e.tenantId(), e.versionId());
        artifacts.save(e.tenantId(), e.versionId(), ArtifactType.TEXT, e.textObjectUri());
        if (version.status() == VersionStatus.UPLOADED) {
            documents.saveVersion(version.moveTo(VersionStatus.EXTRACTED, clock.instant()));
        }
    }

    public void onCleaned(DocumentCleaned e) {
        DocumentVersion version = requireVersion(e.tenantId(), e.versionId());
        artifacts.save(e.tenantId(), e.versionId(), ArtifactType.CLEAN, e.cleanObjectUri());
        documents.saveCleaning(new VersionCleaning(e.tenantId(), e.versionId(), e.qualityScore(), e.qualityIssues(),
                e.duplicateOf(), e.exactDuplicate(), e.cleanedAt()));
        if (version.status() == VersionStatus.EXTRACTED) {
            documents.saveVersion(version.moveTo(VersionStatus.CLEANED, clock.instant()));
        }
    }

    public void onPiiProcessed(DocumentPiiProcessed e) {
        Instant now = clock.instant();
        DocumentVersion version = requireVersion(e.tenantId(), e.versionId());
        if (version.status() != VersionStatus.EXTRACTED && version.status() != VersionStatus.CLEANED) {
            return;
        }
        Document doc = documents.findDocument(e.tenantId(), version.documentId())
                .orElseThrow(() -> CatalogException.notFound("Document", version.documentId()));
        KnowledgeSpace space = spaces.findSpace(e.tenantId(), doc.spaceId())
                .orElseThrow(() -> CatalogException.notFound("Space", doc.spaceId()));
        DocumentVersion processed = version.moveTo(VersionStatus.PII_PROCESSED, now);
        artifacts.save(e.tenantId(), e.versionId(), ArtifactType.ANONYMIZED, e.anonymizedObjectUri());
        if (screening) {
            documents.saveVersion(processed);
            return;
        }
        decide(processed, doc, space, e.anonymizedObjectUri(), e.suspiciousInstructions(), null, now);
    }

    /** Only a version still waiting after privacy-service is decided; a repeated event changes nothing. */
    public void onScreened(DocumentScreened e) {
        DocumentVersion version = requireVersion(e.tenantId(), e.versionId());
        if (version.status() != VersionStatus.PII_PROCESSED) {
            return;
        }
        Document doc = documents.findDocument(e.tenantId(), version.documentId())
                .orElseThrow(() -> CatalogException.notFound("Document", version.documentId()));
        KnowledgeSpace space = spaces.findSpace(e.tenantId(), doc.spaceId())
                .orElseThrow(() -> CatalogException.notFound("Space", doc.spaceId()));
        var found = new VersionScreening(e.tenantId(), e.versionId(), e.screened(), e.note(), e.residualPii(),
                e.summary(), e.keywords(), e.language(), e.suggestedClassification() == null ? null
                        : Classification.ofLevel(Math.clamp(e.suggestedClassification(), 0, 3)), e.screenedAt());
        documents.saveScreening(found);
        decide(version, doc, space, e.anonymizedObjectUri(), e.suspiciousInstructions(), found, clock.instant());
    }

    private void decide(DocumentVersion processed, Document doc, KnowledgeSpace space, String anonymizedObjectUri,
            int suspiciousInstructions, @Nullable VersionScreening found, Instant now) {
        VersionCleaning cleaning = documents.findCleaning(processed.tenantId(), processed.id()).orElse(null);
        boolean human = space.reviewPolicy().needsHumanReview(processed.classification(), suspiciousInstructions)
                || (found != null && found.needsHumanReview(processed.classification()))
                || (cleaning != null && cleaning.needsHumanReview(minQuality));
        if (human) {
            documents.saveVersion(processed.moveTo(VersionStatus.IN_REVIEW, now));
            var task = new ReviewTask(Ids.newId("rvw", now), processed.tenantId(), doc.spaceId(), doc.id(),
                    processed.id(), processed.createdBy(),
                    space.reviewPolicy().requiredApprovals(processed.classification()), ReviewTask.Status.OPEN,
                    List.of(), now, now.plus(reviewSla));
            reviews.save(task);
            reviewQueue.requested(task, doc.title(), processed.number(), processed.classification(),
                    suspiciousInstructions, found, cleaning);
        } else {
            documents.saveVersion(processed.moveTo(VersionStatus.APPROVED, now));
            var payload = new DocumentApproved(processed.tenantId(), doc.spaceId(), doc.id(), processed.id(), null,
                    true, now, processed.classification().level(), anonymizedObjectUri, doc.title());
            events.publish(Topics.DOCUMENT_APPROVED,
                    EventEnvelope.of("document.approved", processed.tenantId(), null, payload, now));
        }
    }

    private DocumentVersion requireVersion(String tenantId, String versionId) {
        return documents.findVersion(tenantId, versionId)
                .orElseThrow(() -> CatalogException.notFound("Version", versionId));
    }
}
