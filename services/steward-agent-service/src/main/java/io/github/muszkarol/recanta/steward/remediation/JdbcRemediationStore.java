package io.github.muszkarol.recanta.steward.remediation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcRemediationStore implements RemediationStore {

    private final JdbcClient jdbc;

    public JdbcRemediationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insert(RemediationRun r) {
        return jdbc.sql("""
                INSERT INTO remediation_run (run_id, tenant_id, recall_id, status, replacement_version_id, space_ids,
                    answers, changed, truncated, attempts, next_attempt_at, last_error, decided_by, created_at,
                    proposed_at, decided_at)
                VALUES (:id, :tenant, :recall, :status, :replacement, :spaces, :answers, :changed, :truncated,
                    :attempts, :next, :error, :decidedBy, :created, :proposed, :decided)
                ON CONFLICT (tenant_id, recall_id) DO NOTHING
                """)
                .paramSource(params(r)).update() == 1;
    }

    @Override
    public Optional<RemediationRun> claimDue(Instant now, Duration lease) {
        return jdbc.sql("""
                UPDATE remediation_run SET lease_until = :until
                WHERE run_id = (
                    SELECT run_id FROM remediation_run
                    WHERE status = 'QUEUED' AND next_attempt_at <= :now
                        AND (lease_until IS NULL OR lease_until < :now)
                    ORDER BY next_attempt_at LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING *
                """)
                .param("until", Timestamp.from(now.plus(lease))).param("now", Timestamp.from(now))
                .query(JdbcRemediationStore::run).optional();
    }

    @Override
    public void extendLease(String runId, Instant until) {
        jdbc.sql("UPDATE remediation_run SET lease_until = ? WHERE run_id = ?")
                .params(Timestamp.from(until), runId).update();
    }

    @Override
    public void save(RemediationRun r) {
        jdbc.sql("""
                UPDATE remediation_run SET status = :status, replacement_version_id = :replacement,
                    space_ids = :spaces, answers = :answers, changed = :changed, truncated = :truncated,
                    attempts = :attempts, next_attempt_at = :next, last_error = :error, decided_by = :decidedBy,
                    proposed_at = :proposed, decided_at = :decided, lease_until = NULL
                WHERE run_id = :id
                """)
                .paramSource(params(r)).update();
    }

    @Override
    public Optional<RemediationRun> find(String tenantId, String runId) {
        return jdbc.sql("SELECT * FROM remediation_run WHERE tenant_id = ? AND run_id = ?").params(tenantId, runId)
                .query(JdbcRemediationStore::run).optional();
    }

    @Override
    public List<RemediationRun> forRecall(String tenantId, String recallId) {
        return jdbc.sql("SELECT * FROM remediation_run WHERE tenant_id = ? AND recall_id = ? ORDER BY created_at")
                .params(tenantId, recallId).query(JdbcRemediationStore::run).list();
    }

    @Override
    public List<RemediationRun> recent(String tenantId, int limit) {
        return jdbc.sql("SELECT * FROM remediation_run WHERE tenant_id = ? ORDER BY created_at DESC LIMIT ?")
                .params(tenantId, limit).query(JdbcRemediationStore::run).list();
    }

    @Override
    public void insert(RemediationItem i) {
        jdbc.sql("""
                INSERT INTO remediation_item (run_id, answer_id, tenant_id, outcome, note, question_ct, original_ct,
                    corrected_ct, excluded, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (run_id, answer_id) DO NOTHING
                """)
                .params(i.runId(), i.answerId(), i.tenantId(), i.outcome().name(), i.note(), i.questionCt(),
                        i.originalCt(), i.correctedCt(), i.excluded(), Timestamp.from(i.createdAt()))
                .update();
    }

    @Override
    public Set<String> answered(String runId) {
        return new HashSet<>(jdbc.sql("SELECT answer_id FROM remediation_item WHERE run_id = ?").params(runId)
                .query(String.class).list());
    }

    @Override
    public List<RemediationItem> items(String runId) {
        return jdbc.sql("SELECT * FROM remediation_item WHERE run_id = ? ORDER BY created_at, answer_id")
                .params(runId).query(JdbcRemediationStore::item).list();
    }

    @Override
    public boolean exclude(String runId, String answerId, boolean excluded) {
        return jdbc.sql("UPDATE remediation_item SET excluded = ? WHERE run_id = ? AND answer_id = ?")
                .params(excluded, runId, answerId).update() == 1;
    }

    private static MapSqlParameterSource params(RemediationRun r) {
        return new MapSqlParameterSource()
                .addValue("id", r.runId()).addValue("tenant", r.tenantId()).addValue("recall", r.recallId())
                .addValue("status", r.status().name()).addValue("replacement", r.replacementVersionId())
                .addValue("spaces", r.spaceIds().toArray(String[]::new)).addValue("answers", r.answers())
                .addValue("changed", r.changed()).addValue("truncated", r.truncated())
                .addValue("attempts", r.attempts()).addValue("next", ts(r.nextAttemptAt()))
                .addValue("error", r.lastError()).addValue("decidedBy", r.decidedBy())
                .addValue("created", ts(r.createdAt())).addValue("proposed", ts(r.proposedAt()))
                .addValue("decided", ts(r.decidedAt()));
    }

    private static RemediationRun run(ResultSet rs, int row) throws SQLException {
        return new RemediationRun(rs.getString("run_id"), rs.getString("tenant_id"), rs.getString("recall_id"),
                RunStatus.valueOf(rs.getString("status")), rs.getString("replacement_version_id"),
                List.of((String[]) rs.getArray("space_ids").getArray()), rs.getInt("answers"), rs.getInt("changed"),
                rs.getBoolean("truncated"), rs.getInt("attempts"), instant(rs, "next_attempt_at"),
                rs.getString("last_error"), rs.getString("decided_by"), instant(rs, "created_at"),
                nullableInstant(rs, "proposed_at"), nullableInstant(rs, "decided_at"));
    }

    private static RemediationItem item(ResultSet rs, int row) throws SQLException {
        return new RemediationItem(rs.getString("run_id"), rs.getString("answer_id"), rs.getString("tenant_id"),
                ItemOutcome.valueOf(rs.getString("outcome")), rs.getString("note"), rs.getString("question_ct"),
                rs.getString("original_ct"), rs.getString("corrected_ct"), rs.getBoolean("excluded"),
                instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column).toInstant();
    }

    private static @Nullable Instant nullableInstant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }

    private static @Nullable Timestamp ts(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
