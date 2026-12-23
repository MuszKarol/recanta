package io.github.muszkarol.recanta.access.adapter.web;

import io.github.muszkarol.recanta.access.application.AccessDecisions.Subject;
import io.github.muszkarol.recanta.access.application.AccessDecisions;
import io.github.muszkarol.recanta.access.application.AccessException;
import io.github.muszkarol.recanta.access.domain.Decision;
import io.github.muszkarol.recanta.access.domain.Explanation;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.SpaceDecision;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Service-to-service calls with the message shapes of {@code contracts/proto/access_decision.proto}. */
@RestController
@RequestMapping("/internal/access")
class DecisionController {

    private final AccessDecisions decisions;

    DecisionController(AccessDecisions decisions) {
        this.decisions = decisions;
    }

    record Caller(@NotBlank String tenantId, @NotBlank String subjectId, @Nullable String actorId,
            @Nullable String clientId, @Nullable String purpose) {

        Subject subject() {
            return new Subject(tenantId, subjectId, actorId, clientId, purpose);
        }
    }

    record Model(@Nullable String name, @Nullable String hosting) {

        ModelUse use() {
            return ModelUse.of(name, hosting);
        }
    }

    record DecideRequest(@Valid @NotNull Caller caller, @Nullable Model model,
            @Nullable List<String> requestedSpaceIds) {}

    record DecideResponse(boolean allowed, List<String> allowedSpaceIds, int maxLevel, @Nullable String denialReason,
            List<SpaceDecision> spaces) {

        static DecideResponse of(Decision d) {
            return new DecideResponse(d.allowed(), d.spaces().stream().map(SpaceDecision::spaceId).toList(),
                    d.maxLevel(), d.denialReason() == null ? null : d.denialReason().name(), d.spaces());
        }
    }

    record SimulateRequest(@Valid @NotNull Caller caller, @Nullable Model model,
            @Nullable List<String> requestedSpaceIds, @NotBlank @Size(max = 200) String reason) {}

    record ExplainRequest(@Valid @NotNull Caller caller, @Nullable String documentId, @Nullable String spaceId,
            @Nullable Model model) {}

    @PostMapping("/decide")
    DecideResponse decide(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DecideRequest r) {
        requireDecideScope(jwt);
        return DecideResponse.of(decisions.decide(r.caller().subject(), model(r.model()),
                r.requestedSpaceIds() == null ? List.of() : r.requestedSpaceIds()));
    }

    /** As {@code decide}, for a subject whose token the caller does not hold; audited with the reason. */
    @PostMapping("/simulate")
    DecideResponse simulate(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SimulateRequest r) {
        requireScope(jwt, AccessDecisions.SIMULATE_SCOPE);
        return DecideResponse.of(decisions.simulate(CallerContext.from(jwt), r.caller().subject(), model(r.model()),
                r.requestedSpaceIds() == null ? List.of() : r.requestedSpaceIds(), r.reason()));
    }

    @PostMapping("/explain")
    Explanation explain(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ExplainRequest r) {
        requireDecideScope(jwt);
        return decisions.explain(r.caller().subject(), r.documentId(), r.spaceId(), model(r.model()));
    }

    static ModelUse model(@Nullable Model model) {
        return model == null ? ModelUse.of(null, null) : model.use();
    }

    private static void requireDecideScope(Jwt jwt) {
        requireScope(jwt, AccessDecisions.DECIDE_SCOPE);
    }

    private static void requireScope(Jwt jwt, String required) {
        String scope = jwt.getClaimAsString("scope");
        if (scope == null || !List.of(scope.trim().split("\\s+")).contains(required)) {
            throw new AccessException(AccessException.Code.FORBIDDEN, "Token lacks scope " + required);
        }
    }
}
