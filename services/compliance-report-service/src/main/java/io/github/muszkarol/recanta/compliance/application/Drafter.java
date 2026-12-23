package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.compliance.domain.Assessment;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.Facts;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.contracts.events.BreachReportDrafted;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Turns pending reports into drafts once the recall's reach is known. The clock keeps running meanwhile, so it
 * never gives up: it retries with backoff capped at the policy's maximum.
 */
public class Drafter {

    public static final String SYSTEM = "compliance-report-service";
    private static final Logger LOG = LoggerFactory.getLogger(Drafter.class);

    private final CompliancePorts.ReportStore reports;
    private final FactsBuilder facts;
    private final VersionHasher hasher;
    private final RetryPolicy retry;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final TransactionOperations tx;
    private final Clock clock;
    private final Duration lease;
    private final int batchSize;

    public Drafter(CompliancePorts.ReportStore reports, FactsBuilder facts, VersionHasher hasher, RetryPolicy retry,
            DomainEventPublisher events, AuditClient audit, TransactionOperations tx, Clock clock, Duration lease,
            int batchSize) {
        this.reports = reports;
        this.facts = facts;
        this.hasher = hasher;
        this.retry = retry;
        this.events = events;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
        this.lease = lease;
        this.batchSize = batchSize;
    }

    public int batchSize() {
        return batchSize;
    }

    /** @return how many reports were claimed */
    public int draftDue() {
        List<BreachReport> due = reports.claimDue(clock.instant(), lease, batchSize);
        due.forEach(this::draft);
        return due.size();
    }

    private void draft(BreachReport report) {
        Instant now = clock.instant();
        FactsBuilder.Outcome outcome;
        try {
            outcome = facts.build(report.tenantId(), report.recallId());
        } catch (RuntimeException e) {
            LOG.warn("Cannot read recall {} for report {}: {}", report.recallId(), report.reportId(), e.toString());
            outcome = new FactsBuilder.NotReady("Recall or reach unavailable: " + e.getClass().getSimpleName());
        }
        switch (outcome) {
            case FactsBuilder.Ready ready -> tx.executeWithoutResult(s -> addVersion(report, ready.facts(), null,
                    SYSTEM, now));
            case FactsBuilder.NotReady notReady -> reports.save(report.retryAt(
                    now.plus(retry.delayAfter(report.attempts() + 1)), notReady.why(), now));
            case FactsBuilder.NotApplicable na -> tx.executeWithoutResult(s -> {
                reports.save(report.notApplicable(na.why(), now));
                record(report, "breach.report.not_applicable", SYSTEM, now, Map.of("reason", na.why()));
            });
        }
    }

    /** Saves the next version and announces it; used for the first draft, refreshes and assessments. */
    ReportVersion addVersion(BreachReport report, Facts content, @Nullable Assessment assessment, String actorId,
            Instant now) {
        int next = report.version() + 1;
        BreachReport updated = report.withVersion(next, content.awarenessAt(),
                assessment == null ? null : assessment.risk(), now);
        var version = new ReportVersion(report.reportId(), next, content, assessment,
                hasher.hash(report.reportId(), next, content, assessment), actorId, now);
        reports.saveVersion(version);
        reports.save(updated);
        var payload = new BreachReportDrafted(report.tenantId(), report.reportId(), report.recallId(), next,
                content.impactHash(), content.dataSubjects(), content.dataCategories(), content.awarenessAt(),
                content.deadline(), now);
        events.publish(Topics.BREACH_REPORT_DRAFTED,
                EventEnvelope.of("breach.report.drafted", report.tenantId(), null, payload, now));
        record(report, "breach.report.drafted", actorId, now, Map.of("version", Integer.toString(next),
                "hash", version.hash(), "deadline", content.deadline().toString()));
        return version;
    }

    void record(BreachReport report, String action, String actorId, Instant now, Map<String, String> details) {
        audit.record(new AuditEvent(now, report.tenantId(), SYSTEM.equals(actorId) ? "SYSTEM" : "USER", actorId,
                action, "breach_report", report.reportId(), "OK", null, details));
    }
}
