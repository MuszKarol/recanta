package io.github.muszkarol.recanta.catalog.application;

import io.github.muszkarol.recanta.catalog.application.port.out.ArtifactRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.DocumentRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.ReviewTaskRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceAccess;
import io.github.muszkarol.recanta.catalog.domain.ArtifactType;
import io.github.muszkarol.recanta.catalog.domain.CatalogException;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.ReviewDecision;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * Steward review of document versions; four-eyes for Restricted content. Every check runs before the first write,
 * so a refused decision leaves nothing to roll back and can be reported in the transaction that received it.
 */
@Transactional(noRollbackFor = {CatalogException.class, IllegalArgumentException.class})
public class ReviewService {

    private final ReviewTaskRepository reviews;
    private final DocumentRepository documents;
    private final ArtifactRepository artifacts;
    private final SpaceAccess access;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final Clock clock;
    private final CatalogReviews reviewQueue;

    public ReviewService(ReviewTaskRepository reviews, DocumentRepository documents, ArtifactRepository artifacts,
            SpaceAccess access, DomainEventPublisher events, AuditClient audit, Clock clock,
            CatalogReviews reviewQueue) {
        this.reviews = reviews;
        this.documents = documents;
        this.artifacts = artifacts;
        this.access = access;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
        this.reviewQueue = reviewQueue;
    }

    @Transactional(readOnly = true)
    public List<ReviewTask> openTasks(CallerContext caller) {
        return reviews.findOpen(caller.tenantId(), access.spacesWith(caller.subjectId(), "steward"));
    }

    public ReviewTask decide(CallerContext caller, String taskId, boolean approve, @Nullable String comment,
            @Nullable Classification reclassifyTo) {
        Instant now = clock.instant();
        ReviewTask task = reviews.findTask(caller.tenantId(), taskId)
                .orElseThrow(() -> CatalogException.notFound("Review", taskId));
        if (!access.has(caller.subjectId(), "steward", task.spaceId())) {
            throw CatalogException.forbidden("Steward role required on space " + task.spaceId());
        }
        ReviewTask decided = task.decide(new ReviewDecision(caller.subjectId(), approve, comment, now));
        DocumentVersion version = documents.findVersion(caller.tenantId(), task.versionId())
                .orElseThrow(() -> CatalogException.notFound("Version", task.versionId()));
        @Nullable String anonymized = decided.status() != ReviewTask.Status.APPROVED ? null
                : artifacts.find(caller.tenantId(), task.versionId(), ArtifactType.ANONYMIZED)
                        .orElseThrow(() -> CatalogException.conflict("No anonymized artifact for " + task.versionId()));

        reviews.save(decided);
        if (reclassifyTo != null && reclassifyTo != version.classification()) {
            version = version.reclassify(reclassifyTo, now);
            documents.saveVersion(version);
        }
        reviewQueue.stateChanged(decided, null, null);
        switch (decided.status()) {
            case APPROVED -> {
                documents.saveVersion(version.moveTo(VersionStatus.APPROVED, now));
                var payload = new DocumentApproved(caller.tenantId(), task.spaceId(), task.documentId(),
                        task.versionId(), caller.subjectId(), false, now, version.classification().level(),
                        Objects.requireNonNull(anonymized), documents.findDocument(caller.tenantId(),
                                task.documentId()).map(d -> d.title()).orElse(""));
                events.publish(Topics.DOCUMENT_APPROVED,
                        EventEnvelope.of("document.approved", caller.tenantId(), null, payload, now));
            }
            case REJECTED -> documents.saveVersion(version.moveTo(VersionStatus.REJECTED, now));
            case OPEN -> { }
        }
        audit.record(new AuditEvent(now, caller.tenantId(), caller.actorType(), caller.subjectId(),
                approve ? "review.approved" : "review.rejected", "version", task.versionId(),
                decided.status().name(), null, comment == null ? Map.of() : Map.of("comment", comment)));
        return decided;
    }

    /**
     * Applies a decision made in review-service under the same rules as {@link #decide}; one they refuse is reported
     * back with the reason.
     */
    public void onDecision(ReviewDecisionMade d) {
        if (d.kind() != ReviewKind.DOCUMENT_VERSION) {
            return;
        }
        var reviewer = new CallerContext(d.tenantId(), d.reviewerId(), null, "review-service", null, null, null,
                Set.copyOf(d.reviewerScopes()));
        try {
            decide(reviewer, d.subjectId(), d.approve(), d.comment(),
                    d.classification() == null ? null : Classification.ofLevel(d.classification()));
        } catch (CatalogException | IllegalArgumentException e) {
            reviews.findTask(d.tenantId(), d.subjectId())
                    .ifPresent(task -> reviewQueue.stateChanged(task, d.reviewerId(), e.getMessage()));
        }
    }
}
