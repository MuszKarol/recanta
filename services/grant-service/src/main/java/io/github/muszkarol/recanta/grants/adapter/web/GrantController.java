package io.github.muszkarol.recanta.grants.adapter.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.grants.application.Grants;
import io.github.muszkarol.recanta.grants.application.port.in.GrantRequest;
import io.github.muszkarol.recanta.grants.domain.Anonymization;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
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

/** Same contract as the MVP grant module of retrieval-service, plus listing by status and renewal. */
@RestController
@RequestMapping("/api/grants")
class GrantController {

    private final Grants grants;

    GrantController(Grants grants) {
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

    record RenewRequest(@NotNull @Future Instant expiresAt) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Grant request(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateGrantRequest r) {
        return grants.request(CallerContext.from(jwt), new GrantRequest(r.agentId(), r.spaceIds(), r.purposes(),
                r.maxLevel(), r.anonymization(), r.allowedModels() == null ? Set.of() : r.allowedModels(),
                r.maxChunks(), r.expiresAt()));
    }

    @GetMapping
    List<Grant> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Nullable String agentId,
            @RequestParam(required = false) @Nullable GrantStatus status,
            @RequestParam(defaultValue = "50") int limit) {
        return grants.list(CallerContext.from(jwt), agentId, status, limit);
    }

    @GetMapping("/{grantId}")
    Grant get(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId) {
        return grants.get(CallerContext.from(jwt), grantId);
    }

    @PostMapping("/{grantId}/approve")
    Grant approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId) {
        return grants.approve(CallerContext.from(jwt), grantId);
    }

    @PostMapping("/{grantId}/reject")
    Grant reject(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId, @Valid @RequestBody ReasonRequest r) {
        return grants.reject(CallerContext.from(jwt), grantId, r.reason());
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

    @PostMapping("/{grantId}/renew")
    @ResponseStatus(HttpStatus.CREATED)
    Grant renew(@AuthenticationPrincipal Jwt jwt, @PathVariable String grantId, @Valid @RequestBody RenewRequest r) {
        return grants.renew(CallerContext.from(jwt), grantId, r.expiresAt());
    }
}
