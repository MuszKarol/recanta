package io.github.muszkarol.recanta.commons.context;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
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

    /** @throws MissingClaimException when the tenant, the subject or a delegated actor is missing or malformed */
    public static CallerContext from(Jwt jwt) {
        String tenant = jwt.getClaimAsString("tenant_id");
        if (tenant == null || tenant.isBlank()) {
            throw new MissingClaimException("tenant_id");
        }
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new MissingClaimException("sub");
        }
        return new CallerContext(
                tenant,
                subject,
                actor(jwt),
                jwt.getClaimAsString("azp"),
                jwt.getClaimAsString("purpose"),
                jwt.getClaimAsString("sid"),
                jwt.getId(),
                scopes(jwt.getClaimAsString("scope")));
    }

    private static @Nullable String actor(Jwt jwt) {
        if (!jwt.hasClaim("act")) {
            return null;
        }
        if (jwt.getClaims().get("act") instanceof Map<?, ?> act && act.get("sub") instanceof String sub
                && !sub.isBlank()) {
            return sub;
        }
        throw new MissingClaimException("act.sub");
    }

    private static Set<String> scopes(@Nullable String scope) {
        if (scope == null || scope.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(scope.strip().split("\\s+")).collect(Collectors.toUnmodifiableSet());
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

    /** The audit actor type: AGENT when an agent acts for the subject, USER otherwise. */
    public String actorType() {
        return isDelegated() ? "AGENT" : "USER";
    }

    public boolean hasScope(String scope) {
        return scopes.contains(scope);
    }
}
