package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

/** An agent missed the ACK deadline of a revocation; its grants are suspended until it acknowledges. */
public record RevocationOverdue(
        String tenantId,
        String revocationId,
        String recallId,
        String agentId,
        Instant ackDeadline,
        Instant detectedAt) {}
