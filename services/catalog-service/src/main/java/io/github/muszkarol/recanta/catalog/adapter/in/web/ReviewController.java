package io.github.muszkarol.recanta.catalog.adapter.in.web;

import io.github.muszkarol.recanta.catalog.application.ReviewService;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reviews")
class ReviewController {

    private final ReviewService reviews;

    ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    record ApproveRequest(@Nullable String comment, @Nullable Classification classification) {}

    record RejectRequest(@NotBlank String reason) {}

    @GetMapping
    List<ReviewTask> open(@AuthenticationPrincipal Jwt jwt) {
        return reviews.openTasks(CallerContext.from(jwt));
    }

    @PostMapping("/{taskId}/approve")
    ReviewTask approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String taskId,
            @RequestBody(required = false) @Nullable ApproveRequest r) {
        return reviews.decide(CallerContext.from(jwt), taskId, true, r == null ? null : r.comment(),
                r == null ? null : r.classification());
    }

    @PostMapping("/{taskId}/reject")
    ReviewTask reject(@AuthenticationPrincipal Jwt jwt, @PathVariable String taskId,
            @Valid @RequestBody RejectRequest r) {
        return reviews.decide(CallerContext.from(jwt), taskId, false, r.reason(), null);
    }
}
