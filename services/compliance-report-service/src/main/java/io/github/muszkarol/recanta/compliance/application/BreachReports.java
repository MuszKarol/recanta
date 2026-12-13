package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.compliance.domain.Assessment;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ComplianceException.Code;
import io.github.muszkarol.recanta.compliance.domain.ComplianceException;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.contracts.events.BreachReportDecided;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * The DPO's work on a report. Reading needs {@code recall:read} or {@code recall:dpo}; every change, the Art. 34
 * list and the exports need {@code recall:dpo}.
 */
@Transactional
public class BreachReports {

    private static final Logger log = LoggerFactory.getLogger(BreachReports.class);

    public static final String READ_SCOPE = "recall:read";
    public static final String DPO_SCOPE = "recall:dpo";
    private static final int MAX_LIST = 200;

    public record VersionInfo(int version, String hash, @Nullable BreachRisk risk, String createdBy,
            Instant createdAt) {}

    public record ReportView(BreachReport report, @Nullable Long hoursLeft, @Nullable ReportVersion current,
            List<VersionInfo> versions, List<ExportRecord> exports) {}

    public record AssessmentInput(@Nullable BreachRisk risk, @Nullable String consequences,
            @Nullable String measuresProposed, @Nullable String dpoContact, @Nullable String delayReason) {}

    /** Pseudonym tokens of the people to inform under Art. 34; privacy-service resolves them for the DPO. */
    public record DataSubjects(String reportId, String impactId, List<String> tokens) {}

    public record Download(ExportRecord export, byte[] content) {}

    private final CompliancePorts.ReportStore reports;
    private final CompliancePorts.ExportStore exports;
    private final CompliancePorts.TimelineStore timeline;
    private final CompliancePorts.ImpactSource impacts;
    private final CompliancePorts.Renderer renderer;
    private final CompliancePorts.Archive archive;
    private final FactsBuilder facts;
    private final Drafter drafter;
    private final EvidencePackage evidence;
    private final DomainEventPublisher events;
    private final Clock clock;

    public BreachReports(CompliancePorts.ReportStore reports, CompliancePorts.ExportStore exports,
            CompliancePorts.TimelineStore timeline, CompliancePorts.ImpactSource impacts,
            CompliancePorts.Renderer renderer, CompliancePorts.Archive archive, FactsBuilder facts, Drafter drafter,
            EvidencePackage evidence, DomainEventPublisher events, Clock clock) {
        this.reports = reports;
        this.exports = exports;
        this.timeline = timeline;
        this.impacts = impacts;
        this.renderer = renderer;
        this.archive = archive;
        this.facts = facts;
        this.drafter = drafter;
        this.evidence = evidence;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ReportView> list(CallerContext caller, @Nullable ReportStatus status, int limit) {
        requireRead(caller);
        return reports.list(caller.tenantId(), status, Math.clamp(limit, 1, MAX_LIST)).stream()
                .map(r -> new ReportView(r, r.hoursLeft(clock.instant()), null, List.of(), List.of())).toList();
    }

    @Transactional(readOnly = true)
    public ReportView get(CallerContext caller, String reportId) {
        requireRead(caller);
        return view(load(caller, reportId));
    }

    @Transactional(readOnly = true)
    public ReportView byRecall(CallerContext caller, String recallId) {
        requireRead(caller);
        return view(reports.findByRecall(caller.tenantId(), recallId).orElseThrow(
                () -> new ComplianceException(Code.NOT_FOUND, "No breach report for recall " + recallId)));
    }

    /** Computes the facts again, e.g. after more ACKs arrived, keeping the current assessment. */
    public ReportView refresh(CallerContext caller, String reportId) {
        requireDpo(caller);
        BreachReport report = requireDraft(load(caller, reportId));
        if (!(facts.build(caller.tenantId(), report.recallId()) instanceof FactsBuilder.Ready ready)) {
            throw new ComplianceException(Code.CONFLICT, "The recall's reach is no longer available");
        }
        drafter.addVersion(report, ready.facts(), current(report).assessment(), caller.subjectId(), clock.instant());
        return view(load(caller, reportId));
    }

    public ReportView assess(CallerContext caller, String reportId, AssessmentInput input) {
        requireDpo(caller);
        BreachReport report = requireDraft(load(caller, reportId));
        Instant now = clock.instant();
        var assessment = new Assessment(input.risk(), input.consequences(), input.measuresProposed(),
                input.dpoContact(), input.delayReason(), caller.subjectId(), now);
        drafter.addVersion(report, current(report).facts(), assessment, caller.subjectId(), now);
        return view(load(caller, reportId));
    }

    public ReportView decide(CallerContext caller, String reportId, @Nullable BreachDecision decision,
            @Nullable String justification) {
        requireDpo(caller);
        if (decision == null) {
            throw new ComplianceException(Code.INVALID, "decision is required");
        }
        BreachReport report = load(caller, reportId);
        Instant now = clock.instant();
        BreachReport decided = report.decide(decision, justification, current(report).assessment(),
                caller.subjectId(), now);
        reports.save(decided);
        var d = decided.decision();
        var payload = new BreachReportDecided(decided.tenantId(), decided.reportId(), decided.recallId(),
                decided.version(), decided.risk(), d.decision(), d.decidedBy(), d.late(), now);
        events.publish(Topics.BREACH_REPORT_DECIDED,
                EventEnvelope.of("breach.report.decided", decided.tenantId(), null, payload, now));
        drafter.record(decided, "breach.report.decided", caller.subjectId(), now, Map.of("decision",
                d.decision().name(), "risk", decided.risk().name(), "late", Boolean.toString(d.late()),
                "version", Integer.toString(decided.version())));
        return view(decided);
    }

    public DataSubjects dataSubjects(CallerContext caller, String reportId) {
        requireDpo(caller);
        BreachReport report = load(caller, reportId);
        ReportVersion version = current(report);
        if (version.assessment() == null || version.assessment().risk() != BreachRisk.HIGH) {
            throw new ComplianceException(Code.CONFLICT,
                    "People are informed under Art. 34 only when the risk is assessed as HIGH");
        }
        List<String> tokens = impacts.dataSubjects(caller.tenantId(), version.facts().impactId());
        drafter.record(report, "breach.data_subjects_listed", caller.subjectId(), clock.instant(),
                Map.of("subjects", Integer.toString(tokens.size())));
        return new DataSubjects(reportId, version.facts().impactId(), tokens);
    }

    public ExportRecord export(CallerContext caller, String reportId, @Nullable ExportFormat format) {
        requireDpo(caller);
        if (format == null) {
            throw new ComplianceException(Code.INVALID, "format is required");
        }
        BreachReport report = load(caller, reportId);
        ReportVersion version = current(report);
        Instant now = clock.instant();
        byte[] content = switch (format) {
            case DOCX, PDF -> renderer.render(report, version, format);
            case EVIDENCE -> {
                String impactId = version.facts().impactId();
                yield evidence.build(version, impacts.impact(caller.tenantId(), impactId),
                        impacts.verify(caller.tenantId(), impactId),
                        timeline.timeline(caller.tenantId(), report.recallId()), now);
            }
        };
        String exportId = Ids.newId("bex", now);
        String key = report.tenantId() + "/" + report.recallId() + "/" + reportId + "/v" + version.version() + "/"
                + exportId + "." + format.extension();
        String uri = archive.put(key, content, format.contentType());
        var export = new ExportRecord(exportId, report.tenantId(), reportId, version.version(), format, uri,
                VersionHasher.sha256(content), content.length, caller.subjectId(), now);
        exports.save(export);
        drafter.record(report, "breach.report.exported", caller.subjectId(), now, Map.of("format", format.name(),
                "version", Integer.toString(version.version()), "sha256", export.sha256()));
        return export;
    }

    @Transactional(readOnly = true)
    public Download download(CallerContext caller, String reportId, String exportId) {
        requireDpo(caller);
        load(caller, reportId);
        ExportRecord export = exports.export(caller.tenantId(), reportId, exportId)
                .orElseThrow(() -> new ComplianceException(Code.NOT_FOUND, "Export " + exportId + " not found"));
        byte[] content = archive.get(export.uri()).orElseThrow(() -> {
            log.warn("Archived file of export {} is missing: {}", exportId, export.uri());
            return new ComplianceException(Code.GONE,
                    "The archived file of export " + exportId + " is missing; create a new export");
        });
        if (!VersionHasher.sha256(content).equals(export.sha256())) {
            log.error("Archived file of export {} does not match its SHA-256", exportId);
            throw new ComplianceException(Code.INTEGRITY,
                    "The archived file of export " + exportId + " does not match its SHA-256");
        }
        return new Download(export, content);
    }

    private ReportView view(BreachReport report) {
        List<ReportVersion> versions = reports.versions(report.reportId());
        return new ReportView(report, report.hoursLeft(clock.instant()),
                versions.isEmpty() ? null : versions.getLast(),
                versions.stream().map(v -> new VersionInfo(v.version(), v.hash(),
                        v.assessment() == null ? null : v.assessment().risk(), v.createdBy(), v.createdAt())).toList(),
                exports.exports(report.tenantId(), report.reportId()));
    }

    private ReportVersion current(BreachReport report) {
        return reports.version(report.reportId(), report.version()).orElseThrow(
                () -> new ComplianceException(Code.CONFLICT, "Report " + report.reportId() + " has no draft yet"));
    }

    private BreachReport load(CallerContext caller, String reportId) {
        return reports.find(caller.tenantId(), reportId)
                .orElseThrow(() -> new ComplianceException(Code.NOT_FOUND, "Report " + reportId + " not found"));
    }

    private static BreachReport requireDraft(BreachReport report) {
        if (report.status() != ReportStatus.DRAFT) {
            throw new ComplianceException(Code.CONFLICT, "Report " + report.reportId() + " is " + report.status());
        }
        return report;
    }

    private static void requireRead(CallerContext caller) {
        if (!caller.hasScope(READ_SCOPE) && !caller.hasScope(DPO_SCOPE)) {
            throw new ComplianceException(Code.FORBIDDEN, "Token lacks scope " + READ_SCOPE);
        }
    }

    private static void requireDpo(CallerContext caller) {
        if (!caller.hasScope(DPO_SCOPE)) {
            throw new ComplianceException(Code.FORBIDDEN, "Only the DPO (scope " + DPO_SCOPE + ") can do this");
        }
    }
}
