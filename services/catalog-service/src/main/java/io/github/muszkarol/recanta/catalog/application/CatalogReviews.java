package io.github.muszkarol.recanta.catalog.application;

import io.github.muszkarol.recanta.catalog.domain.ReviewDecision;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.catalog.domain.VersionCleaning;
import io.github.muszkarol.recanta.catalog.domain.VersionScreening;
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
import java.util.LinkedHashMap;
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
            int suspiciousInstructions, @Nullable VersionScreening screening, @Nullable VersionCleaning cleaning) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("documentId", task.documentId());
        details.put("versionId", task.versionId());
        details.put("classification", classification.name());
        details.put("suspiciousInstructions", String.valueOf(suspiciousInstructions));
        if (screening != null) {
            details.put("screened", String.valueOf(screening.screened()));
            details.put("residualPii", String.valueOf(screening.residualTotal()));
            if (screening.note() != null) {
                details.put("screeningNote", screening.note());
            }
            if (screening.suggestedClassification() != null) {
                details.put("suggestedClassification", screening.suggestedClassification().name());
            }
            if (screening.summary() != null) {
                details.put("summary", screening.summary());
            }
            if (!screening.keywords().isEmpty()) {
                details.put("keywords", String.join(", ", screening.keywords()));
            }
        }
        if (cleaning != null) {
            details.put("qualityScore", String.valueOf(cleaning.qualityScore()));
            if (!cleaning.qualityIssues().isEmpty()) {
                details.put("qualityIssues", String.join(", ", cleaning.qualityIssues()));
            }
            if (cleaning.duplicateOf() != null) {
                details.put("duplicateOf", cleaning.duplicateOf());
                details.put("exactDuplicate", String.valueOf(cleaning.exactDuplicate()));
            }
        }
        var payload = new ReviewRequested(task.tenantId(), ReviewKind.DOCUMENT_VERSION, task.id(),
                documentTitle + " v" + versionNumber, List.of(task.spaceId()), task.submittedBy(),
                task.requiredApprovals(), List.of(STEWARD), details, task.createdAt(), task.dueAt());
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
