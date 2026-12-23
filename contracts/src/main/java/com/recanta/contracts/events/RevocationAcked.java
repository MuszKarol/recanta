package com.recanta.contracts.events;

import java.time.Instant;

public record RevocationAcked(
        String tenantId,
        String revocationId,
        String agentId,
        int removedCount,
        Instant ackedAt) {}
