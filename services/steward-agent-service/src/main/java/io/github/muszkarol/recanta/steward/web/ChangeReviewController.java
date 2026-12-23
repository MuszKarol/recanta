package io.github.muszkarol.recanta.steward.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.steward.proposal.ChangeReview;
import io.github.muszkarol.recanta.steward.proposal.ChangeReviews;
import io.github.muszkarol.recanta.steward.proposal.Outcome;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** What steward-agent concluded about published versions, for stewards tuning the change classifier. */
@RestController
@RequestMapping("/api/steward/change-reviews")
class ChangeReviewController {

    static final String READ_SCOPE = "recall:read";

    /** @param acceptanceRate accepted share of proposals reviewers decided; null before the first decision */
    record Stats(Map<Outcome, Long> outcomes, @Nullable Double acceptanceRate) {}

    private final ChangeReviews reviews;

    ChangeReviewController(ChangeReviews reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    List<ChangeReview> recent(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "50") int limit) {
        return reviews.recent(caller(jwt).tenantId(), Math.clamp(limit, 1, 200));
    }

    @GetMapping("/stats")
    Stats stats(@AuthenticationPrincipal Jwt jwt) {
        Map<Outcome, Long> counts = reviews.countByOutcome(caller(jwt).tenantId());
        long accepted = counts.getOrDefault(Outcome.ACCEPTED, 0L);
        long decided = accepted + counts.getOrDefault(Outcome.REJECTED, 0L);
        return new Stats(counts, decided == 0 ? null : (double) accepted / decided);
    }

    private static CallerContext caller(Jwt jwt) {
        CallerContext caller = CallerContext.from(jwt);
        if (!caller.scopes().contains(READ_SCOPE)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing scope " + READ_SCOPE);
        }
        return caller;
    }
}
