package io.github.muszkarol.recanta.contracts.model;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** Caller identity as carried in events; mirrors the JWT claims listed in the usage trace design. */
public record Caller(
        String tenantId,
        String subjectId,
        @Nullable String actorId,
        @Nullable String clientId,
        @Nullable String purpose,
        @Nullable String sessionId,
        @Nullable String tokenId,
        List<String> scopes) {

    public Caller {
        scopes = List.copyOf(scopes);
    }
}
