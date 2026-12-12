package io.github.muszkarol.recanta.ingestion.connector;

import io.github.muszkarol.recanta.ingestion.connector.SyncedItem.ItemState;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSourceStore implements SourceStore {

    private final JdbcClient jdbc;

    JdbcSourceStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Source s) {
        jdbc.sql("""
                INSERT INTO connector_source (id, tenant_id, space_id, name, connection, kind, scope, owner_id,
                    interval_minutes, enabled, next_sync_at, last_run_at, last_status, last_error, created_at)
                VALUES (:id, :tenant, :space, :name, :connection, :kind, :scope, :owner, :interval, :enabled, :next,
                    :lastRun, :lastStatus, :lastError, :created)
                ON CONFLICT (id) DO UPDATE SET owner_id = EXCLUDED.owner_id,
                    interval_minutes = EXCLUDED.interval_minutes, enabled = EXCLUDED.enabled,
                    next_sync_at = EXCLUDED.next_sync_at, last_error = EXCLUDED.last_error
                """)
                .param("id", s.id()).param("tenant", s.tenantId()).param("space", s.spaceId())
                .param("name", s.name()).param("connection", s.connection()).param("kind", s.kind().name())
                .param("scope", s.scope()).param("owner", s.ownerId()).param("interval", s.intervalMinutes())
                .param("enabled", s.enabled()).param("next", Timestamp.from(s.nextSyncAt()))
                .param("lastRun", ts(s.lastRunAt()))
                .param("lastStatus", s.lastStatus() == null ? null : s.lastStatus().name())
                .param("lastError", s.lastError()).param("created", Timestamp.from(s.createdAt()))
                .update();
    }

    @Override
    public Optional<Source> find(String tenantId, String id) {
        return jdbc.sql("SELECT * FROM connector_source WHERE tenant_id = :tenant AND id = :id")
                .param("tenant", tenantId).param("id", id).query(JdbcSourceStore::source).optional();
    }

    @Override
    public List<Source> list(String tenantId) {
        return jdbc.sql("SELECT * FROM connector_source WHERE tenant_id = :tenant ORDER BY created_at DESC")
                .param("tenant", tenantId).query(JdbcSourceStore::source).list();
    }

    @Override
    public List<Source> claimDue(Instant now, Duration lease, int limit) {
        return jdbc.sql("""
                UPDATE connector_source s SET lease_until = :leaseUntil,
                    next_sync_at = CAST(:now AS TIMESTAMPTZ) + make_interval(mins => s.interval_minutes)
                WHERE s.id IN (SELECT id FROM connector_source
                    WHERE enabled AND next_sync_at <= :now AND (lease_until IS NULL OR lease_until < :now)
                    ORDER BY next_sync_at LIMIT :limit FOR UPDATE SKIP LOCKED)
                RETURNING s.*
                """)
                .param("now", Timestamp.from(now)).param("leaseUntil", Timestamp.from(now.plus(lease)))
                .param("limit", limit).query(JdbcSourceStore::source).list();
    }

    @Override
    public void release(String sourceId) {
        jdbc.sql("UPDATE connector_source SET lease_until = NULL WHERE id = :id").param("id", sourceId).update();
    }

    @Override
    public Optional<SyncedItem> item(String sourceId, String externalId) {
        return jdbc.sql("SELECT * FROM connector_item WHERE source_id = :source AND external_id = :external")
                .param("source", sourceId).param("external", externalId).query(JdbcSourceStore::item).optional();
    }

    @Override
    public List<SyncedItem> activeItems(String sourceId) {
        return jdbc.sql("SELECT * FROM connector_item WHERE source_id = :source AND state <> 'REMOVED'")
                .param("source", sourceId).query(JdbcSourceStore::item).list();
    }

    @Override
    public void saveItem(SyncedItem i) {
        jdbc.sql("""
                INSERT INTO connector_item (source_id, external_id, tenant_id, document_id, fingerprint, state, note,
                    synced_at)
                SELECT :source, :external, tenant_id, :doc, :fingerprint, :state, :note, :at
                FROM connector_source WHERE id = :source
                ON CONFLICT (source_id, external_id) DO UPDATE SET document_id = EXCLUDED.document_id,
                    fingerprint = EXCLUDED.fingerprint, state = EXCLUDED.state, note = EXCLUDED.note,
                    synced_at = EXCLUDED.synced_at
                """)
                .param("source", i.sourceId()).param("external", i.externalId()).param("doc", i.documentId())
                .param("fingerprint", i.fingerprint()).param("state", i.state().name()).param("note", i.note())
                .param("at", Timestamp.from(i.syncedAt()))
                .update();
    }

    @Override
    public void finishRun(SyncRun r) {
        jdbc.sql("""
                INSERT INTO connector_run (id, source_id, tenant_id, started_at, finished_at, status, created,
                    updated, unchanged, skipped, removed, failed, truncated, error, failures)
                VALUES (:id, :source, :tenant, :started, :finished, :status, :created, :updated, :unchanged,
                    :skipped, :removed, :failed, :truncated, :error, :failures)
                """)
                .param("id", r.id()).param("source", r.sourceId()).param("tenant", r.tenantId())
                .param("started", Timestamp.from(r.startedAt())).param("finished", Timestamp.from(r.finishedAt()))
                .param("status", r.status().name()).param("created", r.created()).param("updated", r.updated())
                .param("unchanged", r.unchanged()).param("skipped", r.skipped()).param("removed", r.removed())
                .param("failed", r.failed()).param("truncated", r.truncated()).param("error", r.error())
                .param("failures", r.failures().toArray(String[]::new))
                .update();
        jdbc.sql("""
                UPDATE connector_source SET last_run_at = :finished, last_status = :status,
                    last_error = coalesce(:error, CASE WHEN enabled THEN NULL ELSE last_error END)
                WHERE id = :source
                """)
                .param("finished", Timestamp.from(r.finishedAt())).param("status", r.status().name())
                .param("error", r.error()).param("source", r.sourceId())
                .update();
    }

    @Override
    public void disable(String sourceId, String reason) {
        jdbc.sql("UPDATE connector_source SET enabled = FALSE, last_error = :reason WHERE id = :id")
                .param("reason", reason).param("id", sourceId).update();
    }

    @Override
    public List<SyncRun> runs(String tenantId, String sourceId, int limit) {
        return jdbc.sql("""
                SELECT * FROM connector_run WHERE tenant_id = :tenant AND source_id = :source
                ORDER BY started_at DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("source", sourceId).param("limit", limit)
                .query(JdbcSourceStore::run).list();
    }

    private static Source source(ResultSet rs, int row) throws SQLException {
        String status = rs.getString("last_status");
        return new Source(rs.getString("id"), rs.getString("tenant_id"), rs.getString("space_id"),
                rs.getString("name"), rs.getString("connection"), ConnectorKind.valueOf(rs.getString("kind")),
                rs.getString("scope"), rs.getString("owner_id"), rs.getInt("interval_minutes"),
                rs.getBoolean("enabled"), rs.getTimestamp("next_sync_at").toInstant(),
                instant(rs.getTimestamp("last_run_at")), status == null ? null : RunStatus.valueOf(status),
                rs.getString("last_error"), rs.getTimestamp("created_at").toInstant());
    }

    private static SyncedItem item(ResultSet rs, int row) throws SQLException {
        return new SyncedItem(rs.getString("source_id"), rs.getString("external_id"), rs.getString("document_id"),
                rs.getString("fingerprint"), ItemState.valueOf(rs.getString("state")), rs.getString("note"),
                rs.getTimestamp("synced_at").toInstant());
    }

    private static SyncRun run(ResultSet rs, int row) throws SQLException {
        Array failures = rs.getArray("failures");
        return new SyncRun(rs.getString("id"), rs.getString("source_id"), rs.getString("tenant_id"),
                rs.getTimestamp("started_at").toInstant(), rs.getTimestamp("finished_at").toInstant(),
                RunStatus.valueOf(rs.getString("status")), rs.getInt("created"), rs.getInt("updated"),
                rs.getInt("unchanged"), rs.getInt("skipped"), rs.getInt("removed"), rs.getInt("failed"),
                rs.getBoolean("truncated"), rs.getString("error"), List.of((String[]) failures.getArray()));
    }

    private static @Nullable Timestamp ts(@Nullable Instant at) {
        return at == null ? null : Timestamp.from(at);
    }

    private static @Nullable Instant instant(@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
