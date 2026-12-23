package io.github.muszkarol.recanta.grants.application;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.contracts.model.ReviewerRole;
import io.github.muszkarol.recanta.grants.domain.Grant;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Tells review-service which grants wait for approval and how each review stands. */
public class GrantReviews {

    static final ReviewerRole STEWARD = new ReviewerRole("STEWARD", "steward", null);

    private final DomainEventPublisher events;
    private final Clock clock;

    public GrantReviews(DomainEventPublisher events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    void requested(Grant g) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("agentId", g.agentId());
        details.put("purposes", String.join(",", g.purposes().stream().sorted().toList()));
        details.put("maxLevel", String.valueOf(g.maxLevel()));
        details.put("anonymization", g.anonymization().name());
        details.put("expiresAt", g.expiresAt().toString());
        if (g.renewalOf() != null) {
            details.put("renewalOf", g.renewalOf());
        }
        var payload = new ReviewRequested(g.tenantId(), ReviewKind.GRANT, g.id(), g.agentId() + " on "
                + String.join(", ", g.spaceIds().stream().sorted().toList()), g.spaceIds().stream().sorted().toList(),
                g.requestedBy(), g.requiredApprovals(), List.of(STEWARD), details, g.createdAt(), null);
        events.publish(Topics.REVIEW_REQUESTED,
                EventEnvelope.of("review.requested", g.tenantId(), null, payload, clock.instant()));
    }

    /**
     * @param rejectedBy the reviewer who rejected the grant; a pending grant ended any other way is withdrawn
     */
    void stateChanged(Grant g, @Nullable String rejectedBy, @Nullable String refusedReviewerId,
            @Nullable String refusedReason) {
        ReviewStatus status = switch (g.status()) {
            case PENDING -> ReviewStatus.OPEN;
            case ACTIVE, SUSPENDED -> ReviewStatus.APPROVED;
            case REVOKED, EXPIRED -> rejectedBy != null ? ReviewStatus.REJECTED : ReviewStatus.WITHDRAWN;
        };
        Instant now = clock.instant();
        var payload = new ReviewStateChanged(g.tenantId(), ReviewKind.GRANT, g.id(), status, g.approvals(),
                rejectedBy, refusedReviewerId, refusedReason, now);
        events.publish(Topics.REVIEW_STATE_CHANGED,
                EventEnvelope.of("review.state_changed", g.tenantId(), null, payload, now));
    }
}
