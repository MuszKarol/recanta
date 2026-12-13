package io.github.muszkarol.recanta.retrieval.adapter.in.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.GrantService;
import io.github.muszkarol.recanta.retrieval.application.port.in.GrantRequest;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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

@RestController
@RequestMapping("/api/grants")
@ConditionalOnProperty(name = "recanta.retrieval.grants", havingValue = "embedded", matchIfMissing = true)
class GrantController {

    private final GrantService grants;

    GrantController(GrantService grants) {
        this.grants = grants;
    }

    record CreateGrantRequest(
            @NotBlank String agentId,
            @NotEmpty Set<String> spaceIds,
            @NotEmpty Set<String> purposes,
            @Min(0) @Max(3) int maxLevel,
            @NotNull Anonymization anonymization,
            @Nullable Set<String> allowedModels,
            @Min(1) @Max(50) int maxChunks,
            @NotNull @Future Instant expiresAt) {}

    record ReasonRequest(@NotBlank String reason) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Grant request(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateGrantRequest r) {
        return grants.request(CallerContext.from(jwt), new GrantRequest(r.agentId(), r.spaceIds(), r.purposes(),
                r.maxLevel(), r.anonymization(), r.allowedModels() == null ? Set.of() : r.allowedModels(),
                r.maxChunks(), r.expiresAt()));
    }

    @GetMapping
    List<Grant> forAgent(@AuthenticationPrincipal Jwt jwt, @RequestParam String agentId) {
        return grants.forAgent(CallerContext.from(jwt), agentId);
    }

    @GetMapping("/{grantId}")
    Grant get(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId) {
        return grants.get(CallerContext.from(jwt), grantId);
    }

    @PostMapping("/{grantId}/approve")
    Grant approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId) {
        return grants.approve(CallerContext.from(jwt), grantId);
    }

    @PostMapping("/{grantId}/revoke")
    Grant revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId, @Valid @RequestBody ReasonRequest r) {
        return grants.revoke(CallerContext.from(jwt), grantId, r.reason());
    }

    @PostMapping("/{grantId}/suspend")
    Grant suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId, @Valid @RequestBody ReasonRequest r) {
        return grants.suspend(CallerContext.from(jwt), grantId, r.reason());
    }

    @PostMapping("/{grantId}/reinstate")
    Grant reinstate(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId) {
        return grants.reinstate(CallerContext.from(jwt), grantId);
    }
}
