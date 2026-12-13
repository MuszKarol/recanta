package io.github.muszkarol.recanta.steward.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.steward.remediation.RemediationException;
import io.github.muszkarol.recanta.steward.remediation.RemediationRun;
import io.github.muszkarol.recanta.steward.remediation.Remediations;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Corrected answers for stewards to review, and the approved ones for recall-service. */
@RestController
@ConditionalOnProperty(name = "recanta.steward.remediation.enabled", havingValue = "true")
class RemediationController {

    record ExcludeRequest(boolean excluded) {}

    private final Remediations remediations;

    RemediationController(Remediations remediations) {
        this.remediations = remediations;
    }

    @GetMapping("/api/steward/remediations")
    List<RemediationRun> runs(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @Nullable String recallId, @RequestParam(defaultValue = "50") int limit) {
        return remediations.runs(CallerContext.from(jwt), recallId, Math.clamp(limit, 1, 200));
    }

    @GetMapping("/api/steward/remediations/{runId}")
    Remediations.RunView run(@AuthenticationPrincipal Jwt jwt, @PathVariable String runId) {
        return remediations.view(CallerContext.from(jwt), runId);
    }

    @PatchMapping("/api/steward/remediations/{runId}/items/{answerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void exclude(@AuthenticationPrincipal Jwt jwt, @PathVariable String runId, @PathVariable String answerId,
            @RequestBody ExcludeRequest request) {
        remediations.exclude(CallerContext.from(jwt), runId, answerId, request.excluded());
    }

    @GetMapping("/internal/steward/remediations/{runId}/corrections")
    Remediations.Corrections corrections(@AuthenticationPrincipal Jwt jwt, @PathVariable String runId) {
        return remediations.corrections(CallerContext.from(jwt), runId);
    }

    @ExceptionHandler(RemediationException.class)
    ProblemDetail failed(RemediationException e) {
        HttpStatus status = switch (e.code()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return ProblemDetail.forStatusAndDetail(status, e.getMessage());
    }
}
