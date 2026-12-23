package io.github.muszkarol.recanta.steward.remediation;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record RemediationRun(
        String runId,
        String tenantId,
        String recallId,
        RunStatus status,
        @Nullable String replacementVersionId,
        List<String> spaceIds,
        int answers,
        int changed,
        boolean truncated,
        int attempts,
        Instant nextAttemptAt,
        @Nullable String lastError,
        @Nullable String decidedBy,
        Instant createdAt,
        @Nullable Instant proposedAt,
        @Nullable Instant decidedAt) {

    public RemediationRun {
        spaceIds = spaceIds == null ? List.of() : List.copyOf(spaceIds);
    }

    public static RemediationRun queued(String runId, String tenantId, String recallId, Instant now) {
        return new RemediationRun(runId, tenantId, recallId, RunStatus.QUEUED, null, List.of(), 0, 0, false, 0, now,
                null, null, now, null, null);
    }

    /** A run with answers that could not be asked again still goes to review, so a steward sees them. */
    public RemediationRun proposed(String replacement, List<String> spaces, int total, int changedCount,
            boolean anyFailed, boolean cut, Instant now) {
        return new RemediationRun(runId, tenantId, recallId,
                changedCount == 0 && !anyFailed ? RunStatus.NOTHING_TO_CORRECT : RunStatus.PROPOSED, replacement,
                spaces, total,
                changedCount, cut, attempts, nextAttemptAt, null, null, createdAt, now, null);
    }

    public RemediationRun ended(RunStatus next, String error) {
        return new RemediationRun(runId, tenantId, recallId, next, replacementVersionId, spaceIds, answers, changed,
                truncated, attempts, nextAttemptAt, error, decidedBy, createdAt, proposedAt, decidedAt);
    }

    public RemediationRun retryAt(Instant at, String error) {
        return new RemediationRun(runId, tenantId, recallId, status, replacementVersionId, spaceIds, answers, changed,
                truncated, attempts + 1, at, error, decidedBy, createdAt, proposedAt, decidedAt);
    }

    public RemediationRun decided(boolean approve, String reviewerId, Instant now) {
        return new RemediationRun(runId, tenantId, recallId, approve ? RunStatus.APPROVED : RunStatus.REJECTED,
                replacementVersionId, spaceIds, answers, changed, truncated, attempts, nextAttemptAt, lastError,
                reviewerId, createdAt, proposedAt, now);
    }
}
