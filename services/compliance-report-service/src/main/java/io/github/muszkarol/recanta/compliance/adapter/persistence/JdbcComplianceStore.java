package io.github.muszkarol.recanta.compliance.adapter.persistence;

import io.github.muszkarol.recanta.compliance.application.CompliancePorts;
import io.github.muszkarol.recanta.compliance.domain.Assessment;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.Decision;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.compliance.domain.Facts;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.compliance.domain.TimelineEntry;
import io.github.muszkarol.recanta.compliance.domain.TimelineKind;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public class JdbcComplianceStore implements CompliancePorts.ReportStore, CompliancePorts.ExportStore,
        CompliancePorts.TimelineStore {

    private static final TypeReference<Map<String, String>> DETAILS = new TypeReference<>() {};
    private static final String REPORT = """
            report_id, tenant_id, recall_id, status, awareness_at, deadline, version, risk, decision, justification,
            decided_by, decided_at, late, note, attempts, next_attempt_at, created_at, updated_at""";
    private static final String EXPORT = """
            export_id, tenant_id, report_id, version, format, uri, sha256, size_bytes, created_by, created_at""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public JdbcComplianceStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // Reports

    @Override
    public boolean createIfAbsent(BreachReport r) {
        return jdbc.sql("INSERT INTO breach_report (" + REPORT + ") VALUES (" + "?, ".repeat(17) + "?) "
                        + "ON CONFLICT (tenant_id, recall_id) DO NOTHING")
                .params(params(r)).update() == 1;
    }

    @Override
    public void save(BreachReport r) {
        jdbc.sql("""
                UPDATE breach_report SET status = ?, awareness_at = ?, deadline = ?, version = ?, risk = ?,
                    decision = ?, justification = ?, decided_by = ?, decided_at = ?, late = ?, note = ?, attempts = ?,
                    next_attempt_at = ?, updated_at = ?
                WHERE report_id = ?
                """)
                .params(updateParams(r))
                .update();
    }

    @Override
    public Optional<BreachReport> find(String tenantId, String reportId) {
        return jdbc.sql("SELECT " + REPORT + " FROM breach_report WHERE tenant_id = ? AND report_id = ?")
                .params(tenantId, reportId).query(this::report).optional();
    }

    @Override
    public Optional<BreachReport> findByRecall(String tenantId, String recallId) {
        return jdbc.sql("SELECT " + REPORT + " FROM breach_report WHERE tenant_id = ? AND recall_id = ?")
                .params(tenantId, recallId).query(this::report).optional();
    }

    @Override
    public List<BreachReport> list(String tenantId, @Nullable ReportStatus status, int limit) {
        return jdbc.sql("SELECT " + REPORT + " FROM breach_report WHERE tenant_id = :tenant"
                        + (status == null ? "" : " AND status = :status") + " ORDER BY created_at DESC LIMIT :limit")
                .param("tenant", tenantId).param("status", status == null ? null : status.name())
                .param("limit", limit).query(this::report).list();
    }

    @Override
    public List<BreachReport> claimDue(Instant now, Duration lease, int limit) {
        return jdbc.sql("""
                UPDATE breach_report SET next_attempt_at = :leased
                WHERE report_id IN (
                    SELECT report_id FROM breach_report WHERE status = 'PENDING' AND next_attempt_at <= :now
                    ORDER BY next_attempt_at LIMIT :limit FOR UPDATE SKIP LOCKED)
                RETURNING\s""" + REPORT)
                .param("leased", ts(now.plus(lease))).param("now", ts(now)).param("limit", limit)
                .query(this::report).list();
    }

    @Override
    public void saveVersion(ReportVersion v) {
        jdbc.sql("""
                INSERT INTO breach_report_version (report_id, version, facts, assessment, hash, created_by, created_at)
                VALUES (?, ?, CAST(? AS JSONB), CAST(? AS JSONB), ?, ?, ?)
                """)
                .params(v.reportId(), v.version(), json.writeValueAsString(v.facts()),
                        v.assessment() == null ? null : json.writeValueAsString(v.assessment()), v.hash(),
                        v.createdBy(), ts(v.createdAt()))
                .update();
    }

    @Override
    public Optional<ReportVersion> version(String reportId, int version) {
        return jdbc.sql("SELECT * FROM breach_report_version WHERE report_id = ? AND version = ?")
                .params(reportId, version).query(this::version).optional();
    }

    @Override
    public List<ReportVersion> versions(String reportId) {
        return jdbc.sql("SELECT * FROM breach_report_version WHERE report_id = ? ORDER BY version")
                .params(reportId).query(this::version).list();
    }

    // Exports

    @Override
    public void save(ExportRecord e) {
        jdbc.sql("INSERT INTO breach_export (" + EXPORT + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")
                .params(e.exportId(), e.tenantId(), e.reportId(), e.version(), e.format().name(), e.uri(),
                        e.sha256(), e.sizeBytes(), e.createdBy(), ts(e.createdAt()))
                .update();
    }

    @Override
    public List<ExportRecord> exports(String tenantId, String reportId) {
        return jdbc.sql("SELECT " + EXPORT + " FROM breach_export WHERE tenant_id = ? AND report_id = ? "
                        + "ORDER BY created_at, export_id")
                .params(tenantId, reportId).query(JdbcComplianceStore::export).list();
    }

    @Override
    public Optional<ExportRecord> export(String tenantId, String reportId, String exportId) {
        return jdbc.sql("SELECT " + EXPORT + " FROM breach_export WHERE tenant_id = ? AND report_id = ? "
                        + "AND export_id = ?")
                .params(tenantId, reportId, exportId).query(JdbcComplianceStore::export).optional();
    }

    // Timeline

    @Override
    public void append(TimelineEntry e) {
        jdbc.sql("""
                INSERT INTO recall_timeline (event_id, tenant_id, recall_id, revocation_id, kind, at, actor_id, details)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS JSONB))
                ON CONFLICT (event_id) DO NOTHING
                """)
                .params(e.eventId(), e.tenantId(), e.recallId(), e.revocationId(), e.kind().name(), ts(e.at()),
                        e.actorId(), json.writeValueAsString(e.details()))
                .update();
    }

    @Override
    public @Nullable String recallOfRevocation(String tenantId, String revocationId) {
        return jdbc.sql("""
                SELECT recall_id FROM recall_timeline
                WHERE tenant_id = ? AND revocation_id = ? AND kind = 'REVOCATION_ISSUED'
                """)
                .params(tenantId, revocationId).query(String.class).optional().orElse(null);
    }

    @Override
    public List<TimelineEntry> timeline(String tenantId, String recallId) {
        return jdbc.sql("""
                SELECT * FROM recall_timeline t
                WHERE t.tenant_id = :tenant AND (t.recall_id = :recall OR t.revocation_id IN (
                    SELECT i.revocation_id FROM recall_timeline i
                    WHERE i.tenant_id = :tenant AND i.recall_id = :recall AND i.kind = 'REVOCATION_ISSUED'))
                ORDER BY t.at, t.event_id
                """)
                .param("tenant", tenantId).param("recall", recallId)
                .query((rs, n) -> new TimelineEntry(rs.getString("event_id"), rs.getString("tenant_id"), recallId,
                        rs.getString("revocation_id"), TimelineKind.valueOf(rs.getString("kind")),
                        instant(rs, "at"), rs.getString("actor_id"),
                        json.readValue(rs.getString("details"), DETAILS)))
                .list();
    }

    private static List<Object> params(BreachReport r) {
        Decision d = r.decision();
        return Arrays.asList(r.reportId(), r.tenantId(), r.recallId(), r.status().name(),
                ts(r.awarenessAt()), ts(r.deadline()), r.version(), r.risk() == null ? null : r.risk().name(),
                d == null ? null : d.decision().name(), d == null ? null : d.justification(),
                d == null ? null : d.decidedBy(), d == null ? null : ts(d.decidedAt()), d == null ? null : d.late(),
                r.note(), r.attempts(), ts(r.nextAttemptAt()), ts(r.createdAt()), ts(r.updatedAt()));
    }

    private static List<Object> updateParams(BreachReport r) {
        List<Object> all = params(r);
        List<Object> out = new ArrayList<>(all.subList(3, 16));
        out.add(all.get(17));
        out.add(r.reportId());
        return out;
    }

    private BreachReport report(ResultSet rs, int row) throws SQLException {
        String decision = rs.getString("decision");
        String risk = rs.getString("risk");
        return new BreachReport(rs.getString("report_id"), rs.getString("tenant_id"), rs.getString("recall_id"),
                ReportStatus.valueOf(rs.getString("status")), instant(rs, "awareness_at"), instant(rs, "deadline"),
                rs.getInt("version"), risk == null ? null : BreachRisk.valueOf(risk),
                decision == null ? null : new Decision(BreachDecision.valueOf(decision), rs.getString("justification"),
                        rs.getString("decided_by"), instant(rs, "decided_at"), rs.getBoolean("late")),
                rs.getString("note"), rs.getInt("attempts"), instant(rs, "next_attempt_at"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private ReportVersion version(ResultSet rs, int row) throws SQLException {
        String assessment = rs.getString("assessment");
        return new ReportVersion(rs.getString("report_id"), rs.getInt("version"),
                json.readValue(rs.getString("facts"), Facts.class),
                assessment == null ? null : json.readValue(assessment, Assessment.class), rs.getString("hash"),
                rs.getString("created_by"), instant(rs, "created_at"));
    }

    private static ExportRecord export(ResultSet rs, int row) throws SQLException {
        return new ExportRecord(rs.getString("export_id"), rs.getString("tenant_id"), rs.getString("report_id"),
                rs.getInt("version"), ExportFormat.valueOf(rs.getString("format")), rs.getString("uri"),
                rs.getString("sha256"), rs.getLong("size_bytes"), rs.getString("created_by"),
                instant(rs, "created_at"));
    }

    private static @Nullable Timestamp ts(@Nullable Instant at) {
        return at == null ? null : Timestamp.from(at);
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }
}
