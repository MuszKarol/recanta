package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The owner's view of a review after every change, whether the decision came through review-service or the owner's
 * own API. A decision the owner could not apply is named with its reason.
 */
public record ReviewStateChanged(
        String tenantId,
        ReviewKind kind,
        String subjectId,
        ReviewStatus status,
        List<String> approvedBy,
        @Nullable String rejectedBy,
        @Nullable String refusedReviewerId,
        @Nullable String refusedReason,
        Instant changedAt) {}
