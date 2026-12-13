package io.github.muszkarol.recanta.audit.log;

import io.github.muszkarol.recanta.audit.query.AuditFilter;
import io.github.muszkarol.recanta.commons.hash.HashChain;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public class JdbcAuditStore implements AuditStore {

    private static final TypeReference<Map<String, String>> ATTRIBUTES = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public JdbcAuditStore(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public ChainHead lockHead(String tenantId) {
        jdbc.sql("""
                INSERT INTO audit_chain_head (tenant_id, last_seq, last_hash, updated_at)
                VALUES (:tenant, 0, :genesis, :at) ON CONFLICT (tenant_id) DO NOTHING
                """)
                .param("tenant", tenantId).param("genesis", HashChain.GENESIS)
                .param("at", Timestamp.from(clock.instant())).update();
        return jdbc.sql("SELECT * FROM audit_chain_head WHERE tenant_id = :tenant FOR UPDATE")
                .param("tenant", tenantId).query(JdbcAuditStore::head).single();
    }

    @Override
    public void append(List<ChainedEntry> entries, ChainHead newHead) {
        for (ChainedEntry c : entries) {
            AuditEntry e = c.entry();
            jdbc.sql("""
                    INSERT INTO audit_entry (tenant_id, seq, event_id, occurred_at, recorded_at, service, actor_type,
                        actor_id, action, resource_type, resource_id, decision, trace_id, attributes, prev_hash, hash)
                    VALUES (:tenant, :seq, :eventId, :occurredAt, :recordedAt, :service, :actorType, :actorId,
                        :action, :resourceType, :resourceId, :decision, :traceId, CAST(:attributes AS JSONB),
                        :prevHash, :hash)
                    """)
                    .param("tenant", e.tenantId()).param("seq", c.seq()).param("eventId", e.eventId())
                    .param("occurredAt", Timestamp.from(e.occurredAt()))
                    .param("recordedAt", Timestamp.from(c.recordedAt()))
                    .param("service", e.service()).param("actorType", e.actorType()).param("actorId", e.actorId())
                    .param("action", e.action()).param("resourceType", e.resourceType())
                    .param("resourceId", e.resourceId()).param("decision", e.decision())
                    .param("traceId", e.traceId()).param("attributes", json.writeValueAsString(e.attributes()))
                    .param("prevHash", c.prevHash()).param("hash", c.hash())
                    .update();
        }
        jdbc.sql("""
                UPDATE audit_chain_head SET last_seq = :seq, last_hash = :hash, updated_at = :at
                WHERE tenant_id = :tenant
                """)
                .param("seq", newHead.lastSeq()).param("hash", newHead.lastHash())
                .param("at", Timestamp.from(newHead.updatedAt())).param("tenant", newHead.tenantId()).update();
    }

    @Override
    public boolean contains(String tenantId, String eventId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM audit_entry WHERE tenant_id = :tenant AND event_id = :id)")
                .param("tenant", tenantId).param("id", eventId).query(Boolean.class).single();
    }

    @Override
    public List<ChainHead> heads() {
        return jdbc.sql("SELECT * FROM audit_chain_head ORDER BY tenant_id").query(JdbcAuditStore::head).list();
    }

    @Override
    public List<ChainedEntry> slice(String tenantId, long afterSeq, int limit) {
        return jdbc.sql("""
                SELECT * FROM audit_entry WHERE tenant_id = :tenant AND seq > :after ORDER BY seq LIMIT :limit
                """)
                .param("tenant", tenantId).param("after", afterSeq).param("limit", limit)
                .query(this::entry).list();
    }

    @Override
    public Optional<ChainedEntry> entry(String tenantId, long seq) {
        return jdbc.sql("SELECT * FROM audit_entry WHERE tenant_id = :tenant AND seq = :seq")
                .param("tenant", tenantId).param("seq", seq).query(this::entry).optional();
    }

    @Override
    public List<ChainedEntry> search(String tenantId, AuditFilter f, int limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM audit_entry WHERE tenant_id = :tenant");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("tenant", tenantId);
        condition(sql, params, f.actorId(), "actor_id = :actor", "actor");
        if (f.actionPrefix() != null) {
            sql.append(" AND action LIKE :action");
            params.put("action", f.actionPrefix().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
                    + "%");
        }
        condition(sql, params, f.resourceType(), "resource_type = :resourceType", "resourceType");
        condition(sql, params, f.resourceId(), "resource_id = :resourceId", "resourceId");
        condition(sql, params, f.service(), "service = :service", "service");
        condition(sql, params, f.from() == null ? null : Timestamp.from(f.from()), "occurred_at >= :from", "from");
        condition(sql, params, f.to() == null ? null : Timestamp.from(f.to()), "occurred_at < :to", "to");
        condition(sql, params, f.beforeSeq(), "seq < :before", "before");
        sql.append(" ORDER BY seq DESC LIMIT :limit");
        params.put("limit", limit);
        return jdbc.sql(sql.toString()).params(params).query(this::entry).list();
    }

    private static void condition(StringBuilder sql, Map<String, Object> params, @Nullable Object value, String clause,
            String name) {
        if (value != null) {
            sql.append(" AND ").append(clause);
            params.put(name, value);
        }
    }

    @Override
    public Optional<Anchor> lastAnchor(String tenantId) {
        return anchors(tenantId, 1).stream().findFirst();
    }

    @Override
    public void saveAnchor(Anchor a) {
        jdbc.sql("""
                INSERT INTO audit_anchor (tenant_id, first_seq, last_seq, last_hash, batch_sha256, object_uri,
                    anchored_at)
                VALUES (:tenant, :first, :last, :hash, :sha, :uri, :at)
                """)
                .param("tenant", a.tenantId()).param("first", a.firstSeq()).param("last", a.lastSeq())
                .param("hash", a.lastHash()).param("sha", a.batchSha256()).param("uri", a.manifestUri().toString())
                .param("at", Timestamp.from(a.anchoredAt())).update();
    }

    @Override
    public List<Anchor> anchors(String tenantId, int limit) {
        List<Anchor> anchors = new ArrayList<>();
        jdbc.sql("SELECT * FROM audit_anchor WHERE tenant_id = :tenant ORDER BY last_seq DESC LIMIT :limit")
                .param("tenant", tenantId).param("limit", limit)
                .query(rs -> {
                    anchors.add(new Anchor(rs.getString("tenant_id"), rs.getLong("first_seq"),
                            rs.getLong("last_seq"), rs.getString("last_hash"), rs.getString("batch_sha256"),
                            URI.create(rs.getString("object_uri")), rs.getTimestamp("anchored_at").toInstant()));
                });
        return anchors;
    }

    private static ChainHead head(ResultSet rs, int row) throws SQLException {
        return new ChainHead(rs.getString("tenant_id"), rs.getLong("last_seq"), rs.getString("last_hash"),
                rs.getTimestamp("updated_at").toInstant());
    }

    private ChainedEntry entry(ResultSet rs, int row) throws SQLException {
        AuditEntry e = new AuditEntry(rs.getString("tenant_id"), rs.getString("event_id"),
                rs.getTimestamp("occurred_at").toInstant(), rs.getString("service"), rs.getString("actor_type"),
                rs.getString("actor_id"), rs.getString("action"), rs.getString("resource_type"),
                rs.getString("resource_id"), rs.getString("decision"), rs.getString("trace_id"),
                json.readValue(rs.getString("attributes"), ATTRIBUTES));
        return new ChainedEntry(e, rs.getLong("seq"), rs.getTimestamp("recorded_at").toInstant(),
                rs.getString("prev_hash"), rs.getString("hash"));
    }
}
