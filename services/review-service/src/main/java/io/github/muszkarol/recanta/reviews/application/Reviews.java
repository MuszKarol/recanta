package io.github.muszkarol.recanta.reviews.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.reviews.application.port.out.ReviewRepository;
import io.github.muszkarol.recanta.reviews.application.port.out.ReviewerDirectory;
import io.github.muszkarol.recanta.reviews.domain.ReviewException.Code;
import io.github.muszkarol.recanta.reviews.domain.ReviewException;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import io.github.muszkarol.recanta.reviews.domain.ReviewerRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** The review queue as reviewers use it. */
@Transactional
public class Reviews {

    private final ReviewRepository reviews;
    private final ReviewerDirectory directory;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final Clock clock;
    private final int maxPage;

    public Reviews(ReviewRepository reviews, ReviewerDirectory directory, DomainEventPublisher events,
            AuditClient audit, Clock clock, int maxPage) {
        this.reviews = reviews;
        this.directory = directory;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
        this.maxPage = maxPage;
    }

    /** Items the caller may decide on, submitted, or already decided on. */
    @Transactional(readOnly = true)
    public List<QueueEntry> list(CallerContext caller, @Nullable ReviewStatus status, int limit) {
        var eligibility = new Eligibility(caller, directory);
        return reviews.list(caller.tenantId(), status, Math.clamp(limit, 1, maxPage)).stream()
                .map(item -> entry(caller, eligibility, item))
                .filter(e -> !e.roles().isEmpty() || e.item().submittedBy().equals(caller.subjectId())
                        || e.item().hasActiveDecision(caller.subjectId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public QueueEntry get(CallerContext caller, String reviewId) {
        ReviewItem item = load(caller, reviewId);
        QueueEntry entry = entry(caller, new Eligibility(caller, directory), item);
        if (entry.roles().isEmpty() && !item.submittedBy().equals(caller.subjectId())
                && !item.hasActiveDecision(caller.subjectId())) {
            throw notFound(reviewId);
        }
        return entry;
    }

    public ReviewItem decide(CallerContext caller, String reviewId, boolean approve, @Nullable String comment,
            @Nullable Integer classification) {
        if (caller.isDelegated()) {
            throw new ReviewException(Code.FORBIDDEN, "Reviews are decided by people, not agents");
        }
        ReviewItem item = reviews.lock(caller.tenantId(), reviewId).orElseThrow(() -> notFound(reviewId));
        List<ReviewerRole> roles = new Eligibility(caller, directory).rolesFor(item);
        if (roles.isEmpty()) {
            throw new ReviewException(Code.FORBIDDEN, "The caller holds none of the reviewer roles of " + reviewId);
        }
        Instant now = clock.instant();
        ReviewItem decided = item.decide(caller.subjectId(), approve, comment, classification, now);
        reviews.save(decided);

        List<String> scopes = item.eligibleReviewers().stream().map(ReviewerRole::scope).filter(Objects::nonNull)
                .filter(caller::hasScope).distinct().sorted().toList();
        var payload = new ReviewDecisionMade(item.tenantId(), item.id(), Mapping.kind(item.kind()), item.subjectId(),
                caller.subjectId(), approve, comment, classification, scopes, now);
        events.publish(Topics.REVIEW_DECISION_MADE,
                EventEnvelope.of("review.decision_made", item.tenantId(), null, payload, now));
        audit.record(new AuditEvent(now, item.tenantId(), caller.actorType(), caller.subjectId(),
                approve ? "review.approved" : "review.rejected", "review", item.id(), "OK", null,
                Map.of("kind", item.kind().name(), "subjectId", item.subjectId(), "roles",
                        String.join(",", roles.stream().map(ReviewerRole::name).toList()))));
        return decided;
    }

    private QueueEntry entry(CallerContext caller, Eligibility eligibility, ReviewItem item) {
        List<String> roles = eligibility.rolesFor(item).stream().map(ReviewerRole::name).toList();
        boolean canDecide = !roles.isEmpty() && item.status() == ReviewStatus.OPEN
                && !item.submittedBy().equals(caller.subjectId()) && !item.hasActiveDecision(caller.subjectId());
        return new QueueEntry(item, roles, canDecide, item.overdue(clock.instant()));
    }

    private ReviewItem load(CallerContext caller, String reviewId) {
        return reviews.find(caller.tenantId(), reviewId).orElseThrow(() -> notFound(reviewId));
    }

    private static ReviewException notFound(String reviewId) {
        return new ReviewException(Code.NOT_FOUND, "No review " + reviewId);
    }
}
