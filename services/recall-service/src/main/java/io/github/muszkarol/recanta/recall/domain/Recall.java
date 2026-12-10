package io.github.muszkarol.recanta.recall.domain;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A recall: type, scope, reach and lifecycle.
 *
 * @param awarenessAt when the problem was identified; the GDPR 72 hours run from it for LEAK recalls
 * @param spaceIds    spaces affected by the reach, known after the dry run; approvers need roles on all of them
 */
public record Recall(
        String recallId,
        String tenantId,
        RecallType type,
        Severity severity,
        String reason,
        RecallScope scope,
        @Nullable String replacementVersionId,
        String openedBy,
        Instant openedAt,
        Instant awarenessAt,
        RecallStatus status,
        @Nullable String impactId,
        @Nullable String impactHash,
        List<String> spaceIds,
        List<Approval> approvals,
        @Nullable String notificationsApprovedBy,
        @Nullable String closedBy,
        @Nullable String closeReason,
        Instant updatedAt) {

    public Recall {
        spaceIds = List.copyOf(spaceIds);
        approvals = List.copyOf(approvals);
    }

    public static Recall open(String recallId, String tenantId, RecallType type, Severity severity, String reason,
            RecallScope scope, @Nullable String replacementVersionId, String openedBy, Instant awarenessAt,
            Instant now) {
        return new Recall(recallId, tenantId, type, severity, reason, scope, replacementVersionId, openedBy, now,
                awarenessAt, RecallStatus.OPENED, null, null, List.of(), List.of(), null, null, null, now);
    }

    public RecallPlan plan() {
        return RecallPlan.of(type);
    }

    public Instant breachDeadline() {
        return awarenessAt.plusSeconds(72 * 3600);
    }

    public Recall assessed(String impactId, String impactHash, List<String> affectedSpaces, Instant now) {
        return new Recall(recallId, tenantId, type, severity, reason, scope, replacementVersionId, openedBy, openedAt,
                awarenessAt, RecallStatus.ASSESSED, impactId, impactHash, affectedSpaces, approvals,
                notificationsApprovedBy, closedBy, closeReason, now);
    }

    public Recall withApproval(Approval approval, Instant now) {
        List<Approval> next = new ArrayList<>(approvals);
        next.add(approval);
        return new Recall(recallId, tenantId, type, severity, reason, scope, replacementVersionId, openedBy, openedAt,
                awarenessAt, status, impactId, impactHash, spaceIds, next, notificationsApprovedBy, closedBy,
                closeReason, now);
    }

    public Recall withNotificationsApprovedBy(String actorId, Instant now) {
        return new Recall(recallId, tenantId, type, severity, reason, scope, replacementVersionId, openedBy, openedAt,
                awarenessAt, status, impactId, impactHash, spaceIds, approvals, actorId, closedBy, closeReason, now);
    }

    public Recall moveTo(RecallStatus next, Instant now) {
        return new Recall(recallId, tenantId, type, severity, reason, scope, replacementVersionId, openedBy, openedAt,
                awarenessAt, next, impactId, impactHash, spaceIds, approvals, notificationsApprovedBy, closedBy,
                closeReason, now);
    }

    public Recall finish(RecallStatus finalStatus, String actorId, String why, Instant now) {
        return new Recall(recallId, tenantId, type, severity, reason, scope, replacementVersionId, openedBy, openedAt,
                awarenessAt, finalStatus, impactId, impactHash, spaceIds, approvals, notificationsApprovedBy,
                actorId, why, now);
    }
}
