package io.github.muszkarol.recanta.reviews.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ReviewDecision(
        String reviewerId,
        boolean approve,
        @Nullable String comment,
        @Nullable Integer classification,
        DecisionState state,
        @Nullable String refusedReason,
        Instant decidedAt) {

    public boolean active() {
        return state != DecisionState.REFUSED;
    }

    ReviewDecision accepted() {
        return new ReviewDecision(reviewerId, approve, comment, classification, DecisionState.ACCEPTED, null,
                decidedAt);
    }

    ReviewDecision refused(String reason) {
        return new ReviewDecision(reviewerId, approve, comment, classification, DecisionState.REFUSED, reason,
                decidedAt);
    }
}
