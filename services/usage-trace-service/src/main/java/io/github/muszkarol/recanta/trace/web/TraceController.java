package io.github.muszkarol.recanta.trace.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.ChainedRecord;
import io.github.muszkarol.recanta.trace.query.TraceQueryService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trace")
class TraceController {

    private final TraceQueryService queries;

    TraceController(TraceQueryService queries) {
        this.queries = queries;
    }

    @GetMapping("/documents/{documentId}/usage")
    List<ChainedRecord> documentUsage(@AuthenticationPrincipal Jwt jwt, @PathVariable String documentId) {
        return queries.documentUsage(CallerContext.from(jwt), documentId);
    }

    @GetMapping("/subjects/{subjectId}/usage")
    List<ChainedRecord> subjectUsage(@AuthenticationPrincipal Jwt jwt, @PathVariable String subjectId) {
        return queries.subjectUsage(CallerContext.from(jwt), subjectId);
    }

    @GetMapping("/requests/{requestId}")
    List<ChainedRecord> request(@AuthenticationPrincipal Jwt jwt, @PathVariable String requestId) {
        return queries.request(CallerContext.from(jwt), requestId);
    }

    @GetMapping("/verify")
    ChainVerifier.Result verify(@AuthenticationPrincipal Jwt jwt) {
        return queries.verify(CallerContext.from(jwt));
    }
}
