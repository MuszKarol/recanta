package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.compliance.domain.TimelineEntry;
import io.github.muszkarol.recanta.compliance.domain.TimelineKind;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

class InMemoryComplianceStore implements CompliancePorts.ReportStore, CompliancePorts.ExportStore,
        CompliancePorts.TimelineStore {

    final Map<String, BreachReport> reports = new LinkedHashMap<>();
    final List<ReportVersion> versions = new ArrayList<>();
    final List<ExportRecord> exports = new ArrayList<>();
    final Map<String, TimelineEntry> timeline = new LinkedHashMap<>();

    @Override
    public boolean createIfAbsent(BreachReport report) {
        if (reports.values().stream().anyMatch(r -> r.tenantId().equals(report.tenantId())
                && r.recallId().equals(report.recallId()))) {
            return false;
        }
        reports.put(report.reportId(), report);
        return true;
    }

    @Override
    public void save(BreachReport report) {
        reports.put(report.reportId(), report);
    }

    @Override
    public Optional<BreachReport> find(String tenantId, String reportId) {
        return Optional.ofNullable(reports.get(reportId)).filter(r -> r.tenantId().equals(tenantId));
    }

    @Override
    public Optional<BreachReport> findByRecall(String tenantId, String recallId) {
        return reports.values().stream()
                .filter(r -> r.tenantId().equals(tenantId) && r.recallId().equals(recallId)).findFirst();
    }

    @Override
    public List<BreachReport> list(String tenantId, @Nullable ReportStatus status, int limit) {
        return reports.values().stream().filter(r -> r.tenantId().equals(tenantId))
                .filter(r -> status == null || r.status() == status).limit(limit).toList();
    }

    @Override
    public List<BreachReport> claimDue(Instant now, Duration lease, int limit) {
        List<BreachReport> due = reports.values().stream()
                .filter(r -> r.status() == ReportStatus.PENDING && !r.nextAttemptAt().isAfter(now))
                .sorted(Comparator.comparing(BreachReport::nextAttemptAt)).limit(limit).toList();
        due.forEach(r -> reports.put(r.reportId(), new BreachReport(r.reportId(), r.tenantId(), r.recallId(),
                r.status(), r.awarenessAt(), r.deadline(), r.version(), r.risk(), r.decision(), r.note(),
                r.attempts(), now.plus(lease), r.createdAt(), r.updatedAt())));
        return due;
    }

    @Override
    public void saveVersion(ReportVersion version) {
        if (versions.stream().anyMatch(v -> v.reportId().equals(version.reportId())
                && v.version() == version.version())) {
            throw new IllegalStateException("Duplicate version");
        }
        versions.add(version);
    }

    @Override
    public Optional<ReportVersion> version(String reportId, int version) {
        return versions.stream().filter(v -> v.reportId().equals(reportId) && v.version() == version).findFirst();
    }

    @Override
    public List<ReportVersion> versions(String reportId) {
        return versions.stream().filter(v -> v.reportId().equals(reportId)).toList();
    }

    @Override
    public void save(ExportRecord export) {
        exports.add(export);
    }

    @Override
    public List<ExportRecord> exports(String tenantId, String reportId) {
        return exports.stream().filter(e -> e.tenantId().equals(tenantId) && e.reportId().equals(reportId)).toList();
    }

    @Override
    public Optional<ExportRecord> export(String tenantId, String reportId, String exportId) {
        return exports(tenantId, reportId).stream().filter(e -> e.exportId().equals(exportId)).findFirst();
    }

    @Override
    public void append(TimelineEntry entry) {
        timeline.putIfAbsent(entry.eventId(), entry);
    }

    @Override
    public @Nullable String recallOfRevocation(String tenantId, String revocationId) {
        return timeline.values().stream().filter(e -> e.kind() == TimelineKind.REVOCATION_ISSUED
                        && e.tenantId().equals(tenantId) && revocationId.equals(e.revocationId()))
                .map(TimelineEntry::recallId).findFirst().orElse(null);
    }

    @Override
    public List<TimelineEntry> timeline(String tenantId, String recallId) {
        List<String> revocations = timeline.values().stream()
                .filter(e -> e.kind() == TimelineKind.REVOCATION_ISSUED && recallId.equals(e.recallId()))
                .map(TimelineEntry::revocationId).toList();
        return timeline.values().stream().filter(e -> e.tenantId().equals(tenantId))
                .filter(e -> recallId.equals(e.recallId()) || revocations.contains(e.revocationId()))
                .sorted(Comparator.comparing(TimelineEntry::at)).toList();
    }
}
