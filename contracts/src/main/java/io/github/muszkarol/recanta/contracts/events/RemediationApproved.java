package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;

/** A reviewer approved corrected answers; recall-service reads their text from steward-agent and notifies. */
public record RemediationApproved(
        String tenantId,
        String runId,
        String recallId,
        List<String> answerIds,
        String approvedBy,
        Instant approvedAt) {

    public RemediationApproved {
        answerIds = List.copyOf(answerIds);
    }
}
