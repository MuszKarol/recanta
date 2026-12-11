package io.github.muszkarol.recanta.steward.proposal;

import io.github.muszkarol.recanta.steward.classify.Reason;
import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** What steward-agent concluded about one published version and, for a proposal, what reviewers did with it. */
public record ChangeReview(
        String tenantId,
        String versionId,
        String previousVersionId,
        String documentId,
        int changes,
        Set<Reason> reasons,
        String justification,
        Outcome outcome,
        @Nullable String recallId,
        @Nullable String impactId,
        Instant reviewedAt,
        @Nullable Instant decidedAt) {

    public ChangeReview {
        reasons = Set.copyOf(reasons);
    }
}
