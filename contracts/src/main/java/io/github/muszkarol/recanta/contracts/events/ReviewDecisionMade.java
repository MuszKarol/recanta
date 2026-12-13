package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One reviewer's decision, for the owner to apply under its own rules.
 *
 * @param reviewerScopes the scopes of the reviewer's token that the item's roles name; review-service checked them
 * @param classification a new classification level, for document versions only
 */
public record ReviewDecisionMade(
        String tenantId,
        String reviewId,
        ReviewKind kind,
        String subjectId,
        String reviewerId,
        boolean approve,
        @Nullable String comment,
        @Nullable Integer classification,
        List<String> reviewerScopes,
        Instant decidedAt) {}
