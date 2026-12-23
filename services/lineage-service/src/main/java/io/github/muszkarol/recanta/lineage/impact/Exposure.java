package io.github.muszkarol.recanta.lineage.impact;

import java.time.Instant;
import java.util.List;

/**
 * One affected party with the highest exposure level it reached.
 *
 * @param answerIds answers through which the knowledge reached the party, sorted
 * @param agentIds  agents that carried it, sorted
 */
public record Exposure(
        PartyType type,
        String partyId,
        ExposureLevel level,
        List<String> answerIds,
        List<String> agentIds,
        int requests,
        Instant firstAt,
        Instant lastAt) {

    public Exposure {
        answerIds = List.copyOf(answerIds);
        agentIds = List.copyOf(agentIds);
    }
}
