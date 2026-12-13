package io.github.muszkarol.recanta.grants.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.grants.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.grants.domain.GrantException;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies decisions made in review-service as if the reviewer had called the grant API, under the same rules; a
 * decision those rules refuse is reported back with the reason.
 */
@Transactional
public class GrantReviewDecisions {

    public static final String CLIENT = "review-service";

    private final Grants grants;
    private final GrantRepository repository;
    private final GrantReviews reviews;

    public GrantReviewDecisions(Grants grants, GrantRepository repository, GrantReviews reviews) {
        this.grants = grants;
        this.repository = repository;
        this.reviews = reviews;
    }

    public void onDecision(ReviewDecisionMade d) {
        if (d.kind() != ReviewKind.GRANT) {
            return;
        }
        var reviewer = new CallerContext(d.tenantId(), d.reviewerId(), null, CLIENT, null, null, null,
                Set.copyOf(d.reviewerScopes()));
        try {
            if (d.approve()) {
                grants.approve(reviewer, d.subjectId());
            } else {
                grants.reject(reviewer, d.subjectId(), d.comment() == null ? "rejected in review" : d.comment());
            }
        } catch (GrantException e) {
            repository.find(d.tenantId(), d.subjectId())
                    .ifPresent(g -> reviews.stateChanged(g, null, d.reviewerId(), e.getMessage()));
        }
    }
}
