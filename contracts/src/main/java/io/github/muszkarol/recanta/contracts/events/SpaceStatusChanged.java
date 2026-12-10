package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

/** Kill switch: a frozen space returns nothing to agents until it is unfrozen. */
public record SpaceStatusChanged(
        String tenantId,
        String spaceId,
        boolean frozen,
        String reason,
        String actorId,
        Instant changedAt) {}
