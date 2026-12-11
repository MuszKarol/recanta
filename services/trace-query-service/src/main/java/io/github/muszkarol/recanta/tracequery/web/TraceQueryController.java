package io.github.muszkarol.recanta.tracequery.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.tracequery.usage.TraceQueries;
import io.github.muszkarol.recanta.tracequery.usage.TraceRow;
import io.github.muszkarol.recanta.tracequery.usage.UsageStats;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trace")
class TraceQueryController {

    private final TraceQueries queries;

    TraceQueryController(TraceQueries queries) {
        this.queries = queries;
    }

    @GetMapping("/documents/{documentId}/usage")
    List<TraceRow> documentUsage(@AuthenticationPrincipal Jwt jwt, @PathVariable String documentId) {
        return queries.documentUsage(CallerContext.from(jwt), documentId);
    }

    @GetMapping("/subjects/{subjectId}/usage")
    List<TraceRow> subjectUsage(@AuthenticationPrincipal Jwt jwt, @PathVariable String subjectId) {
        return queries.subjectUsage(CallerContext.from(jwt), subjectId);
    }

    @GetMapping("/requests/{requestId}")
    List<TraceRow> request(@AuthenticationPrincipal Jwt jwt, @PathVariable String requestId) {
        return queries.request(CallerContext.from(jwt), requestId);
    }

    @GetMapping("/agents/{agentId}/usage")
    List<TraceRow> agentUsage(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId) {
        return queries.agentUsage(CallerContext.from(jwt), agentId);
    }

    @GetMapping("/stats")
    UsageStats stats(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to) {
        return queries.stats(CallerContext.from(jwt), from, to);
    }
}
