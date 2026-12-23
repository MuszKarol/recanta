package io.github.muszkarol.recanta.compliance.domain;

import io.github.muszkarol.recanta.compliance.domain.ComplianceException.Code;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The GDPR breach report of one LEAK recall. Recanta drafts it and tracks the deadline; the DPO assesses the risk
 * and decides. Nothing is ever sent to the supervisory authority from here.
 *
 * @param version       current version, 0 while pending
 * @param nextAttemptAt when a pending report tries to read the reach again
 */
public record BreachReport(
        String reportId,
        String tenantId,
        String recallId,
        ReportStatus status,
        @Nullable Instant awarenessAt,
        @Nullable Instant deadline,
        int version,
        @Nullable BreachRisk risk,
        @Nullable Decision decision,
        @Nullable String note,
        int attempts,
        @Nullable Instant nextAttemptAt,
        Instant createdAt,
        Instant updatedAt) {

    public static final Duration NOTIFICATION_WINDOW = Duration.ofHours(72);

    public static BreachReport pending(String reportId, String tenantId, String recallId, Instant now) {
        return new BreachReport(reportId, tenantId, recallId, ReportStatus.PENDING, null, null, 0, null, null, null,
                0, now, now, now);
    }

    public BreachReport retryAt(Instant next, String why, Instant now) {
        requireStatus(ReportStatus.PENDING);
        return new BreachReport(reportId, tenantId, recallId, status, awarenessAt, deadline, version, risk, decision,
                why, attempts + 1, next, createdAt, now);
    }

    public BreachReport notApplicable(String why, Instant now) {
        requireStatus(ReportStatus.PENDING);
        return new BreachReport(reportId, tenantId, recallId, ReportStatus.NOT_APPLICABLE, awarenessAt, deadline,
                version, risk, decision, why, attempts + 1, null, createdAt, now);
    }

    /** A new version from facts computed again or a new assessment; the first one opens the draft. */
    public BreachReport withVersion(int next, Instant awareness, @Nullable BreachRisk assessedRisk, Instant now) {
        if (status == ReportStatus.DECIDED || status == ReportStatus.NOT_APPLICABLE) {
            throw new ComplianceException(Code.CONFLICT, "Report " + reportId + " is " + status);
        }
        if (next != version + 1) {
            throw new ComplianceException(Code.CONFLICT, "Report " + reportId + " is at version " + version);
        }
        return new BreachReport(reportId, tenantId, recallId, ReportStatus.DRAFT, awareness,
                awareness.plus(NOTIFICATION_WINDOW), next, assessedRisk, null, null, attempts, null, createdAt, now);
    }

    /**
     * Art. 33(1): a breach is notified unless it is unlikely to result in a risk, and a late notification states
     * the reasons for the delay.
     */
    public BreachReport decide(BreachDecision choice, String justification, @Nullable Assessment assessment,
            String actorId, Instant now) {
        requireStatus(ReportStatus.DRAFT);
        if (assessment == null) {
            throw new ComplianceException(Code.CONFLICT, "Assess the risk before deciding");
        }
        if (justification == null || justification.isBlank()) {
            throw new ComplianceException(Code.INVALID, "A justification is required");
        }
        if (assessment.risk() != BreachRisk.NONE && choice == BreachDecision.NO_NOTIFICATION) {
            throw new ComplianceException(Code.INVALID,
                    "A breach assessed as " + assessment.risk() + " must be notified (Art. 33(1))");
        }
        boolean late = deadline != null && now.isAfter(deadline);
        if (late && choice == BreachDecision.NOTIFY && assessment.delayReason() == null) {
            throw new ComplianceException(Code.INVALID,
                    "The deadline has passed; the assessment must state the reasons for the delay");
        }
        return new BreachReport(reportId, tenantId, recallId, ReportStatus.DECIDED, awarenessAt, deadline, version,
                assessment.risk(), new Decision(choice, justification.strip(), actorId, now, late), note, attempts,
                null, createdAt, now);
    }

    /** Whole hours left until the deadline, negative when it has passed; null before the first draft. */
    public @Nullable Long hoursLeft(Instant now) {
        return deadline == null ? null : Math.floorDiv(Duration.between(now, deadline).toMinutes(), 60);
    }

    private void requireStatus(ReportStatus expected) {
        if (status != expected) {
            throw new ComplianceException(Code.CONFLICT, "Report " + reportId + " is " + status);
        }
    }
}
