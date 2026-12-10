package io.github.muszkarol.recanta.catalog.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Review queue item for a document version (MVP module of the future review-service). */
public record ReviewTask(
        String id,
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        String submittedBy,
        int requiredApprovals,
        Status status,
        List<ReviewDecision> decisions,
        Instant createdAt,
        Instant dueAt) {

    public enum Status { OPEN, APPROVED, REJECTED }

    public ReviewTask {
        decisions = List.copyOf(decisions);
        if (requiredApprovals < 1) {
            throw new IllegalArgumentException("requiredApprovals must be at least 1");
        }
    }

    public ReviewTask decide(ReviewDecision decision) {
        if (status != Status.OPEN) {
            throw CatalogException.conflict("Review " + id + " is already " + status);
        }
        if (decision.reviewerId().equals(submittedBy)) {
            throw CatalogException.forbidden("The author of a version cannot review it");
        }
        if (decisions.stream().anyMatch(d -> d.reviewerId().equals(decision.reviewerId()))) {
            throw CatalogException.conflict("Reviewer already decided on " + id);
        }
        List<ReviewDecision> all = new ArrayList<>(decisions);
        all.add(decision);
        Status next;
        if (!decision.approved()) {
            next = Status.REJECTED;
        } else if (all.stream().filter(ReviewDecision::approved).count() >= requiredApprovals) {
            next = Status.APPROVED;
        } else {
            next = Status.OPEN;
        }
        return new ReviewTask(id, tenantId, spaceId, documentId, versionId, submittedBy, requiredApprovals, next, all,
                createdAt, dueAt);
    }
}
