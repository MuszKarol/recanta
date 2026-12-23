package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

/**
 * Corrected answers wait for review. Carries counts only; the texts stay in steward-agent-service.
 *
 * @param answers answers of the recall that were regenerated
 * @param changed answers whose correction differs from the original and waits for review
 */
public record RemediationProposed(
        String tenantId,
        String runId,
        String recallId,
        String replacementVersionId,
        int answers,
        int changed,
        Instant proposedAt) {}
