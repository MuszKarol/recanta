package io.github.muszkarol.recanta.reviews.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.reviews.application.port.out.ReviewRepository;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/** Keeps the queue in line with what the owners report. */
@Transactional
public class ReviewProjection {

    public static final String SYSTEM = "review-service";

    private static final Logger log = LoggerFactory.getLogger(ReviewProjection.class);

    private final ReviewRepository reviews;
    private final AuditClient audit;
    private final Clock clock;

    public ReviewProjection(ReviewRepository reviews, AuditClient audit, Clock clock) {
        this.reviews = reviews;
        this.audit = audit;
        this.clock = clock;
    }

    public void onRequested(ReviewRequested event) {
        ReviewRequest request = Mapping.request(event);
        Instant now = clock.instant();
        ReviewItem item = reviews.lockBySubject(request.tenantId(), request.kind(), request.subjectId())
                .map(existing -> existing.requestedAgain(request, now))
                .orElseGet(() -> ReviewItem.open(Ids.newId("rev", now), request, now));
        reviews.save(item);
    }

    public void onStateChanged(ReviewStateChanged event) {
        Optional<ReviewItem> found = reviews.lockBySubject(event.tenantId(), Mapping.kind(event.kind()),
                event.subjectId());
        if (found.isEmpty()) {
            log.warn("State of an unknown review {} {} in {}", event.kind(), event.subjectId(), event.tenantId());
            return;
        }
        reviews.save(found.get().stateChanged(Mapping.status(event.status()), event.approvedBy(), event.rejectedBy(),
                event.refusedReviewerId(), event.refusedReason(), clock.instant()));
    }

    /** Marks open items past their due time, once each, and audits it so the overdue reviews can be followed. */
    public int markOverdue(int limit) {
        Instant now = clock.instant();
        List<ReviewItem> due = reviews.newlyOverdue(now, limit);
        for (ReviewItem item : due) {
            reviews.save(item.markedOverdue(now));
            audit.record(new AuditEvent(now, item.tenantId(), "SYSTEM", SYSTEM, "review.overdue", "review",
                    item.id(), "OK", null, Map.of("kind", item.kind().name(), "subjectId", item.subjectId(),
                            "dueAt", String.valueOf(item.dueAt()))));
        }
        return due.size();
    }
}
