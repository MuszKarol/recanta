package io.github.muszkarol.recanta.ingestion.connector;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A scope in a source system that is mirrored into a space on behalf of its owner, an editor of that space. */
public record Source(
        String id,
        String tenantId,
        String spaceId,
        String name,
        String connection,
        ConnectorKind kind,
        String scope,
        String ownerId,
        int intervalMinutes,
        boolean enabled,
        Instant nextSyncAt,
        @Nullable Instant lastRunAt,
        @Nullable RunStatus lastStatus,
        @Nullable String lastError,
        Instant createdAt) {

    /** Enabling makes the caller the owner, so a source disabled after its owner lost access can be taken over. */
    public Source enabled(String owner, Instant syncAt) {
        return new Source(id, tenantId, spaceId, name, connection, kind, scope, owner, intervalMinutes, true, syncAt,
                lastRunAt, lastStatus, null, createdAt);
    }

    public Source disabled() {
        return new Source(id, tenantId, spaceId, name, connection, kind, scope, ownerId, intervalMinutes, false,
                nextSyncAt, lastRunAt, lastStatus, lastError, createdAt);
    }

    public Source withInterval(int minutes) {
        return new Source(id, tenantId, spaceId, name, connection, kind, scope, ownerId, minutes, enabled, nextSyncAt,
                lastRunAt, lastStatus, lastError, createdAt);
    }

    public Source syncAt(Instant at) {
        return new Source(id, tenantId, spaceId, name, connection, kind, scope, ownerId, intervalMinutes, enabled, at,
                lastRunAt, lastStatus, lastError, createdAt);
    }
}
