package io.github.muszkarol.recanta.reviews.adapter.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.reviews.application.QueueEntry;
import io.github.muszkarol.recanta.reviews.application.Reviews;
import io.github.muszkarol.recanta.reviews.domain.ReviewDecision;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewKind;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Decisions are answered with 202: the owner of the item applies them and the item follows once it reports back.
 */
@RestController
@RequestMapping("/api/reviews")
class ReviewController {

    private final Reviews reviews;

    ReviewController(Reviews reviews) {
        this.reviews = reviews;
    }

    record ApproveRequest(@Nullable String comment, @Nullable @Min(0) @Max(3) Integer classification) {}

    record RejectRequest(@NotBlank String reason) {}

    record ReviewView(
            String id,
            ReviewKind kind,
            String subjectId,
            String title,
            List<String> spaceIds,
            String submittedBy,
            int requiredApprovals,
            List<String> eligibleRoles,
            Map<String, String> details,
            ReviewStatus status,
            List<String> approvedBy,
            @Nullable String rejectedBy,
            List<ReviewDecision> decisions,
            Instant requestedAt,
            @Nullable Instant dueAt,
            boolean overdue,
            List<String> myRoles,
            boolean canDecide) {}

    @GetMapping
    List<ReviewView> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "OPEN") ReviewStatus status, @RequestParam(defaultValue = "50") int limit) {
        return reviews.list(CallerContext.from(jwt), status, limit).stream().map(ReviewController::view).toList();
    }

    @GetMapping("/{reviewId}")
    ReviewView get(@AuthenticationPrincipal Jwt jwt, @PathVariable String reviewId) {
        return view(reviews.get(CallerContext.from(jwt), reviewId));
    }

    @PostMapping("/{reviewId}/approve")
    @ResponseStatus(HttpStatus.ACCEPTED)
    ReviewView approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String reviewId,
            @Valid @RequestBody(required = false) @Nullable ApproveRequest body) {
        CallerContext caller = CallerContext.from(jwt);
        reviews.decide(caller, reviewId, true, body == null ? null : body.comment(),
                body == null ? null : body.classification());
        return view(reviews.get(caller, reviewId));
    }

    @PostMapping("/{reviewId}/reject")
    @ResponseStatus(HttpStatus.ACCEPTED)
    ReviewView reject(@AuthenticationPrincipal Jwt jwt, @PathVariable String reviewId,
            @Valid @RequestBody RejectRequest body) {
        CallerContext caller = CallerContext.from(jwt);
        reviews.decide(caller, reviewId, false, body.reason(), null);
        return view(reviews.get(caller, reviewId));
    }

    private static ReviewView view(QueueEntry entry) {
        ReviewItem i = entry.item();
        return new ReviewView(i.id(), i.kind(), i.subjectId(), i.title(), i.spaceIds(), i.submittedBy(),
                i.requiredApprovals(), i.eligibleReviewers().stream().map(r -> r.name()).toList(), i.details(),
                i.status(), i.approvedBy(), i.rejectedBy(), i.decisions(), i.requestedAt(), i.dueAt(),
                entry.overdue(), entry.roles(), entry.canDecide());
    }
}
