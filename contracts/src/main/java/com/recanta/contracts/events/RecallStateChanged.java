package com.recanta.contracts.events;

import com.recanta.contracts.model.RecallType;
import com.recanta.contracts.model.Severity;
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
