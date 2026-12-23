package com.recanta.reviews.application;

import com.recanta.contracts.events.ReviewRequested;
import com.recanta.reviews.domain.ReviewKind;
import com.recanta.reviews.domain.ReviewRequest;
import com.recanta.reviews.domain.ReviewStatus;
import com.recanta.reviews.domain.ReviewerRole;

/** Between the event contracts and the domain, which keeps its own types. */
final class Mapping {

    private Mapping() {}

    static com.recanta.contracts.model.ReviewKind kind(ReviewKind kind) {
        return com.recanta.contracts.model.ReviewKind.valueOf(kind.name());
    }

    static ReviewKind kind(com.recanta.contracts.model.ReviewKind kind) {
        return ReviewKind.valueOf(kind.name());
    }

    static ReviewStatus status(com.recanta.contracts.model.ReviewStatus status) {
        return ReviewStatus.valueOf(status.name());
    }

    static ReviewRequest request(ReviewRequested e) {
        return new ReviewRequest(e.tenantId(), kind(e.kind()), e.subjectId(), e.title(), e.spaceIds(),
                e.submittedBy(), e.requiredApprovals(),
                e.eligibleReviewers().stream().map(r -> new ReviewerRole(r.name(), r.relation(), r.scope())).toList(),
                e.details(), e.requestedAt(), e.dueAt());
    }
}
