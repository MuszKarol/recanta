package io.github.muszkarol.recanta.reviews.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** What an owner asks to have reviewed, and under which policy. */
public record ReviewRequest(
        String tenantId,
        ReviewKind kind,
        String subjectId,
        String title,
        List<String> spaceIds,
        String submittedBy,
        int requiredApprovals,
        List<ReviewerRole> eligibleReviewers,
        Map<String, String> details,
        Instant requestedAt,
        @Nullable Instant dueAt) {

    public ReviewRequest {
        spaceIds = spaceIds.stream().distinct().sorted().toList();
        eligibleReviewers = List.copyOf(eligibleReviewers);
        details = Map.copyOf(details);
        if (requiredApprovals < 1) {
            throw new IllegalArgumentException("A review needs at least one approval");
        }
        if (eligibleReviewers.isEmpty()) {
            throw new IllegalArgumentException("A review needs at least one reviewer role");
        }
    }
}
