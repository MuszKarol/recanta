package io.github.muszkarol.recanta.audit.query;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Every field narrows the search; {@code actionPrefix} matches {@code grant.} for all grant actions and
 * {@code beforeSeq} pages back from a seq seen on the previous page.
 */
public record AuditFilter(
        @Nullable String actorId,
        @Nullable String actionPrefix,
        @Nullable String resourceType,
        @Nullable String resourceId,
        @Nullable String service,
        @Nullable Instant from,
        @Nullable Instant to,
        @Nullable Long beforeSeq) {

    public static AuditFilter none() {
        return new AuditFilter(null, null, null, null, null, null, null, null);
    }
}
