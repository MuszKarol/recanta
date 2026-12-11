package io.github.muszkarol.recanta.access.adapter.web;

import io.github.muszkarol.recanta.access.application.AccessDecisions.Subject;
import io.github.muszkarol.recanta.access.application.AccessDecisions;
import io.github.muszkarol.recanta.access.domain.Explanation;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** "Why does agent X see document Y", for stewards and auditors of the space. */
@RestController
class ExplainController {

    private final AccessDecisions decisions;

    ExplainController(AccessDecisions decisions) {
        this.decisions = decisions;
    }

    @GetMapping("/api/access/explain")
    Explanation explain(@AuthenticationPrincipal Jwt jwt, @RequestParam String agentId,
            @RequestParam(required = false) @Nullable String userId,
            @RequestParam(required = false) @Nullable String documentId,
            @RequestParam(required = false) @Nullable String spaceId,
            @RequestParam(required = false) @Nullable String purpose,
            @RequestParam(required = false) @Nullable String model,
            @RequestParam(defaultValue = "external") String hosting) {
        CallerContext person = CallerContext.from(jwt);
        Subject subject = userId == null
                ? new Subject(person.tenantId(), agentId, null, agentId, purpose)
                : new Subject(person.tenantId(), userId, agentId, null, purpose);
        return decisions.explainFor(person, subject, documentId, spaceId, ModelUse.of(model, hosting));
    }
}
