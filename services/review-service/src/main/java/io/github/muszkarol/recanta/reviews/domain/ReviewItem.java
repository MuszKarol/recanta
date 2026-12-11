package io.github.muszkarol.recanta.reviews.domain;

import io.github.muszkarol.recanta.reviews.domain.ReviewException.Code;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One entry of the review queue. The owner of the subject applies decisions and reports the outcome; the queue only
 * checks what holds for every kind: the item is open, the reviewer did not submit it, decides once and holds a role.
 */
public record ReviewItem(
        String id,
        String tenantId,
        ReviewKind kind,
        String subjectId,
        String title,
        List<String> spaceIds,
        String submittedBy,
        int requiredApprovals,
        List<ReviewerRole> eligibleReviewers,
        Map<String, String> details,
        ReviewStatus status,
        List<String> approvedBy,
        @Nullable String rejectedBy,
        List<ReviewDecision> decisions,
        Instant requestedAt,
        @Nullable Instant dueAt,
        @Nullable Instant overdueAt,
        Instant updatedAt) {

    public ReviewItem {
        spaceIds = List.copyOf(spaceIds);
        eligibleReviewers = List.copyOf(eligibleReviewers);
        details = Map.copyOf(details);
        approvedBy = List.copyOf(approvedBy);
        decisions = List.copyOf(decisions);
    }

    public static ReviewItem open(String id, ReviewRequest r, Instant now) {
        return new ReviewItem(id, r.tenantId(), r.kind(), r.subjectId(), r.title(), r.spaceIds(), r.submittedBy(),
                r.requiredApprovals(), r.eligibleReviewers(), r.details(), ReviewStatus.OPEN, List.of(), null,
                List.of(), r.requestedAt(), r.dueAt(), null, now);
    }

    /**
     * The owner asked again. An open item takes the new policy and keeps its decisions; a closed one starts a new
     * round.
     */
    public ReviewItem requestedAgain(ReviewRequest r, Instant now) {
        if (status == ReviewStatus.OPEN) {
            return new ReviewItem(id, tenantId, kind, subjectId, r.title(), r.spaceIds(), r.submittedBy(),
                    r.requiredApprovals(), r.eligibleReviewers(), r.details(), status, approvedBy, rejectedBy,
                    decisions, requestedAt, r.dueAt(), Objects.equals(dueAt, r.dueAt()) ? overdueAt : null, now);
        }
        return open(id, r, now);
    }

    public ReviewItem decide(String reviewerId, boolean approve, @Nullable String comment,
            @Nullable Integer classification, Instant now) {
        if (status != ReviewStatus.OPEN) {
            throw new ReviewException(Code.CONFLICT, "Review " + id + " is " + status);
        }
        if (reviewerId.equals(submittedBy)) {
            throw new ReviewException(Code.FORBIDDEN, "The submitter cannot review their own item");
        }
        if (approvedBy.contains(reviewerId) || decisions.stream().anyMatch(d -> d.active()
                && d.reviewerId().equals(reviewerId))) {
            throw new ReviewException(Code.CONFLICT, "Reviewer " + reviewerId + " already decided on " + id);
        }
        if (!approve && (comment == null || comment.isBlank())) {
            throw new ReviewException(Code.INVALID, "A rejection needs a reason");
        }
        if (classification != null && kind != ReviewKind.DOCUMENT_VERSION) {
            throw new ReviewException(Code.INVALID, "Only document versions take a classification");
        }
        List<ReviewDecision> next = new ArrayList<>(decisions);
        next.add(new ReviewDecision(reviewerId, approve, comment, classification, DecisionState.PENDING, null, now));
        return with(status, approvedBy, rejectedBy, next, now);
    }

    /**
     * The owner's view after a change. Pending decisions it counted are accepted; the one it refused, and any still
     * pending once the item closed, are refused. A closed item stays as it closed: an owner may report the end of a
     * subject (a recall cancelled after its rejection) after the review already ended it.
     */
    public ReviewItem stateChanged(ReviewStatus newStatus, List<String> newApprovedBy, @Nullable String newRejectedBy,
            @Nullable String refusedReviewerId, @Nullable String refusedReason, Instant now) {
        if (status != ReviewStatus.OPEN) {
            return this;
        }
        List<ReviewDecision> next = new ArrayList<>(decisions.size());
        for (ReviewDecision d : decisions) {
            next.add(settle(d, newStatus, newApprovedBy, newRejectedBy, refusedReviewerId, refusedReason));
        }
        return with(newStatus, newApprovedBy, newRejectedBy, next, now);
    }

    private static ReviewDecision settle(ReviewDecision d, ReviewStatus status, List<String> approvedBy,
            @Nullable String rejectedBy, @Nullable String refusedReviewerId, @Nullable String refusedReason) {
        if (d.state() != DecisionState.PENDING) {
            return d;
        }
        if (d.approve() ? approvedBy.contains(d.reviewerId()) : d.reviewerId().equals(rejectedBy)) {
            return d.accepted();
        }
        if (d.reviewerId().equals(refusedReviewerId)) {
            return d.refused(refusedReason == null ? "Refused by the owner" : refusedReason);
        }
        if (status != ReviewStatus.OPEN) {
            return d.refused("Review closed as " + status);
        }
        return d;
    }

    public boolean overdue(Instant now) {
        return status == ReviewStatus.OPEN && dueAt != null && !now.isBefore(dueAt);
    }

    public ReviewItem markedOverdue(Instant now) {
        return new ReviewItem(id, tenantId, kind, subjectId, title, spaceIds, submittedBy, requiredApprovals,
                eligibleReviewers, details, status, approvedBy, rejectedBy, decisions, requestedAt, dueAt, now, now);
    }

    public boolean hasActiveDecision(String reviewerId) {
        return approvedBy.contains(reviewerId) || reviewerId.equals(rejectedBy)
                || decisions.stream().anyMatch(d -> d.active() && d.reviewerId().equals(reviewerId));
    }

    private ReviewItem with(ReviewStatus newStatus, List<String> newApprovedBy, @Nullable String newRejectedBy,
            List<ReviewDecision> newDecisions, Instant now) {
        return new ReviewItem(id, tenantId, kind, subjectId, title, spaceIds, submittedBy, requiredApprovals,
                eligibleReviewers, details, newStatus, newApprovedBy, newRejectedBy, newDecisions, requestedAt, dueAt,
                overdueAt, now);
    }
}
