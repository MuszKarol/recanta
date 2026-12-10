package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

/** A revocation webhook gave up after its retries; the agent owner has to be reached another way. */
public record RevocationDeliveryFailed(
        String tenantId,
        String revocationId,
        String agentId,
        int attempts,
        String lastError,
        Instant failedAt) {}
