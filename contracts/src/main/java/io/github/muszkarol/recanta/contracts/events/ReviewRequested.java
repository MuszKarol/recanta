package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewerRole;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Something waits for human review. The owner (catalog, grant or recall service) decides the policy: how many
 * approvals, and who qualifies; review-service keeps the queue.
 *
 * @param subjectId the owner's id of what is reviewed: a catalog review task, a grant or a recall
 */
public record ReviewRequested(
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
        @Nullable Instant dueAt) {}
