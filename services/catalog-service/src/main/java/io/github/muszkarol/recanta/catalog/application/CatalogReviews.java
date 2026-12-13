package io.github.muszkarol.recanta.catalog.application;

import io.github.muszkarol.recanta.catalog.domain.ReviewDecision;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.contracts.model.ReviewerRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Tells review-service which document versions wait for a steward and how each review stands. */
public class CatalogReviews {

    static final ReviewerRole STEWARD = new ReviewerRole("STEWARD", "steward", null);

    private final DomainEventPublisher events;
    private final Clock clock;

    public CatalogReviews(DomainEventPublisher events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    void requested(ReviewTask task, String documentTitle, int versionNumber, Classification classification,
            int suspiciousInstructions) {
        var payload = new ReviewRequested(task.tenantId(), ReviewKind.DOCUMENT_VERSION, task.id(),
                documentTitle + " v" + versionNumber, List.of(task.spaceId()), task.submittedBy(),
                task.requiredApprovals(), List.of(STEWARD), Map.of("documentId", task.documentId(), "versionId",
                        task.versionId(), "classification", classification.name(), "suspiciousInstructions",
                        String.valueOf(suspiciousInstructions)),
                task.createdAt(), task.dueAt());
        events.publish(Topics.REVIEW_REQUESTED,
                EventEnvelope.of("review.requested", task.tenantId(), null, payload, clock.instant()));
    }

    void stateChanged(ReviewTask task, @Nullable String refusedReviewerId, @Nullable String refusedReason) {
        ReviewStatus status = switch (task.status()) {
            case OPEN -> ReviewStatus.OPEN;
            case APPROVED -> ReviewStatus.APPROVED;
            case REJECTED -> ReviewStatus.REJECTED;
        };
        List<String> approvedBy = task.decisions().stream().filter(ReviewDecision::approved)
                .map(ReviewDecision::reviewerId).toList();
        String rejectedBy = task.decisions().stream().filter(d -> !d.approved()).map(ReviewDecision::reviewerId)
                .findFirst().orElse(null);
        Instant now = clock.instant();
        var payload = new ReviewStateChanged(task.tenantId(), ReviewKind.DOCUMENT_VERSION, task.id(), status,
                approvedBy, rejectedBy, refusedReviewerId, refusedReason, now);
        events.publish(Topics.REVIEW_STATE_CHANGED,
                EventEnvelope.of("review.state_changed", task.tenantId(), null, payload, now));
    }
}
