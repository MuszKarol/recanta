package io.github.muszkarol.recanta.reviews.application;

import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.reviews.domain.ReviewKind;
import io.github.muszkarol.recanta.reviews.domain.ReviewRequest;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import io.github.muszkarol.recanta.reviews.domain.ReviewerRole;

/** Between the event contracts and the domain, which keeps its own types. */
final class Mapping {

    private Mapping() {}

    static io.github.muszkarol.recanta.contracts.model.ReviewKind kind(ReviewKind kind) {
        return io.github.muszkarol.recanta.contracts.model.ReviewKind.valueOf(kind.name());
    }

    static ReviewKind kind(io.github.muszkarol.recanta.contracts.model.ReviewKind kind) {
        return ReviewKind.valueOf(kind.name());
    }

    static ReviewStatus status(io.github.muszkarol.recanta.contracts.model.ReviewStatus status) {
        return ReviewStatus.valueOf(status.name());
    }

    static ReviewRequest request(ReviewRequested e) {
        return new ReviewRequest(e.tenantId(), kind(e.kind()), e.subjectId(), e.title(), e.spaceIds(),
                e.submittedBy(), e.requiredApprovals(),
                e.eligibleReviewers().stream().map(r -> new ReviewerRole(r.name(), r.relation(), r.scope())).toList(),
                e.details(), e.requestedAt(), e.dueAt());
    }
}
