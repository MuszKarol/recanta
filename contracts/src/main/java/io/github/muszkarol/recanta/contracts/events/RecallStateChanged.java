package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Published on recall.opened, recall.approved and recall.closed with the new status. */
public record RecallStateChanged(
        String tenantId,
        String recallId,
        RecallType type,
        Severity severity,
        String status,
        String actorId,
        @Nullable String reason,
        Instant changedAt) {}
