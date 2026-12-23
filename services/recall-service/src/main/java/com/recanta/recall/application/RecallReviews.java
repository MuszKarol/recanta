package com.recanta.recall.application;

import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.contracts.events.ReviewRequested;
import com.recanta.contracts.events.ReviewStateChanged;
import com.recanta.contracts.model.ReviewKind;
import com.recanta.contracts.model.ReviewStatus;
import com.recanta.contracts.model.ReviewerRole;
import com.recanta.recall.domain.Approval;
import com.recanta.recall.domain.ApprovalPolicy;
import com.recanta.recall.domain.ApprovalRole;
import com.recanta.recall.domain.Recall;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Tells review-service which recalls wait for approval, with the roles their severity requires, and how each review
 * stands. Time is passed in, because workflow steps run on workflow time.
 */
public class RecallReviews {

    private final DomainEventPublisher events;

    public RecallReviews(DomainEventPublisher events) {
        this.events = events;
    }

    void requested(Recall recall, Instant now) {
        Set<ApprovalRole> required = ApprovalPolicy.required(recall.severity());
        List<ReviewerRole> roles = required.stream().map(role -> role(role, recall)).toList();
        var payload = new ReviewRequested(recall.tenantId(), ReviewKind.RECALL, recall.recallId(),
                recall.type() + " " + recall.severity() + ": " + recall.reason(), recall.spaceIds(), recall.openedBy(),
                required.size(), roles, Map.of("type", recall.type().name(), "severity", recall.severity().name(),
                        "breachDeadline", recall.breachDeadline().toString()),
                now, recall.breachDeadline());
        events.publish(Topics.REVIEW_REQUESTED,
                EventEnvelope.of("review.requested", recall.tenantId(), null, payload, now));
    }

    /** The roles mirror {@code RecallService.roles}: without affected spaces the steward is known by scope alone. */
    static ReviewerRole role(ApprovalRole role, Recall recall) {
        return switch (role) {
            case STEWARD -> new ReviewerRole(role.name(), recall.spaceIds().isEmpty() ? null : "steward",
                    RecallService.APPROVE_SCOPE);
            case SPACE_OWNER -> new ReviewerRole(role.name(), "owner", RecallService.APPROVE_SCOPE);
            case DPO -> new ReviewerRole(role.name(), null, RecallService.DPO_SCOPE);
        };
    }

    void stateChanged(Recall recall, ReviewStatus status, @Nullable String rejectedBy,
            @Nullable String refusedReviewerId, @Nullable String refusedReason, Instant now) {
        var payload = new ReviewStateChanged(recall.tenantId(), ReviewKind.RECALL, recall.recallId(), status,
                recall.approvals().stream().map(Approval::actorId).toList(), rejectedBy, refusedReviewerId,
                refusedReason, now);
        events.publish(Topics.REVIEW_STATE_CHANGED,
                EventEnvelope.of("review.state_changed", recall.tenantId(), null, payload, now));
    }
}
