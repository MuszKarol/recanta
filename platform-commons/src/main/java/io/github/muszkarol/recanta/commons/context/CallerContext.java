package io.github.muszkarol.recanta.commons.context;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Identity of a caller, built only from a token the service validated itself.
 * With token exchange (RFC 8693) {@code subjectId} is the user and {@code actorId} the agent.
 */
public record CallerContext(
        String tenantId,
        String subjectId,
        @Nullable String actorId,
        @Nullable String clientId,
        @Nullable String purpose,
        @Nullable String sessionId,
        @Nullable String tokenId,
        Set<String> scopes) {

    public CallerContext {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(subjectId, "subjectId");
        scopes = Set.copyOf(scopes);
    }

    public static CallerContext from(Jwt jwt) {
        Map<String, Object> act = jwt.getClaimAsMap("act");
        String scope = jwt.getClaimAsString("scope");
        String tenant = jwt.getClaimAsString("tenant_id");
        if (tenant == null || tenant.isBlank()) {
            throw new MissingClaimException("tenant_id");
        }
        if (jwt.getSubject() == null) {
            throw new MissingClaimException("sub");
        }
        return new CallerContext(
                tenant,
                jwt.getSubject(),
                act != null ? (String) act.get("sub") : null,
                jwt.getClaimAsString("azp"),
                jwt.getClaimAsString("purpose"),
                jwt.getClaimAsString("sid"),
                jwt.getId(),
                scope == null || scope.isBlank() ? Set.of() : Set.of(scope.trim().split("\\s+")));
    }

    /** The agent identity: the actor for delegated tokens, the client otherwise. */
    public String agentId() {
        if (actorId != null) {
            return actorId;
        }
        return clientId != null ? clientId : subjectId;
    }

    public boolean isDelegated() {
        return actorId != null;
    }

    public boolean hasScope(String scope) {
        return scopes.contains(scope);
    }
}
