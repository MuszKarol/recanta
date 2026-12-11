package io.github.muszkarol.recanta.audit.web;

import io.github.muszkarol.recanta.audit.log.Anchor;
import io.github.muszkarol.recanta.audit.log.AuditVerifier;
import io.github.muszkarol.recanta.audit.log.ChainedEntry;
import io.github.muszkarol.recanta.audit.query.AuditFilter;
import io.github.muszkarol.recanta.audit.query.AuditQueries;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
class AuditController {

    private final AuditQueries queries;

    AuditController(AuditQueries queries) {
        this.queries = queries;
    }

    record EntryView(long seq, String eventId, Instant occurredAt, Instant recordedAt, String service,
            String actorType, String actorId, String action, String resourceType, String resourceId,
            @Nullable String decision, @Nullable String traceId, Map<String, String> attributes, String hash) {

        static EntryView of(ChainedEntry c) {
            var e = c.entry();
            return new EntryView(c.seq(), e.eventId(), e.occurredAt(), c.recordedAt(), e.service(), e.actorType(),
                    e.actorId(), e.action(), e.resourceType(), e.resourceId(), e.decision(), e.traceId(),
                    e.attributes(), c.hash());
        }
    }

    record Page(List<EntryView> entries, @Nullable Long nextBeforeSeq) {}

    @GetMapping("/events")
    Page events(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @Nullable String actorId,
            @RequestParam(required = false) @Nullable String action,
            @RequestParam(required = false) @Nullable String resourceType,
            @RequestParam(required = false) @Nullable String resourceId,
            @RequestParam(required = false) @Nullable String service,
            @RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to,
            @RequestParam(required = false) @Nullable Long beforeSeq,
            @RequestParam(defaultValue = "100") int limit) {
        List<ChainedEntry> rows = queries.search(CallerContext.from(jwt),
                new AuditFilter(actorId, action, resourceType, resourceId, service, from, to, beforeSeq), limit);
        Long next = rows.size() < limit || rows.isEmpty() ? null : rows.getLast().seq();
        return new Page(rows.stream().map(EntryView::of).toList(), next);
    }

    @GetMapping("/verify")
    AuditVerifier.Result verify(@AuthenticationPrincipal Jwt jwt) {
        return queries.verify(CallerContext.from(jwt));
    }

    @GetMapping("/anchors")
    List<Anchor> anchors(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "30") int limit) {
        return queries.anchors(CallerContext.from(jwt), limit);
    }
}
