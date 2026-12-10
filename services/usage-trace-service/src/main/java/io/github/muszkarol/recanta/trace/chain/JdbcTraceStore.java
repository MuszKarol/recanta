package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcTraceStore implements TraceStore {

    private final JdbcClient jdbc;
    private final Clock clock;

    public JdbcTraceStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public ChainHead lockHead(String tenantId) {
        jdbc.sql("""
                INSERT INTO trace_chain_head (tenant_id, last_seq, last_hash, updated_at)
                VALUES (:tenant, 0, :genesis, :at) ON CONFLICT (tenant_id) DO NOTHING
                """)
                .param("tenant", tenantId).param("genesis", HashChain.GENESIS)
                .param("at", Timestamp.from(clock.instant())).update();
        return jdbc.sql("SELECT * FROM trace_chain_head WHERE tenant_id = :tenant FOR UPDATE")
                .param("tenant", tenantId).query(JdbcTraceStore::head).single();
    }

    @Override
    public void append(List<ChainedRecord> records, ChainHead newHead) {
        for (ChainedRecord c : records) {
            UsageRecord r = c.record();
            jdbc.sql("""
                    INSERT INTO knowledge_usage (tenant_id, seq, event_id, occurred_at, type, request_id, trace_id,
                        subject_id, actor_id, client_id, purpose, channel, tool_name, grant_id, query_hash, space_id,
                        document_id, version_id, chunk_id, classification, rank, score, denial_reason, prev_hash, hash)
                    VALUES (:tenant, :seq, :eventId, :occurredAt, :type, :requestId, :traceId, :subject, :actor,
                        :client, :purpose, :channel, :tool, :grant, :queryHash, :space, :document, :version, :chunk,
                        :classification, :rank, :score, :denial, :prevHash, :hash)
                    """)
                    .param("tenant", r.tenantId()).param("seq", c.seq()).param("eventId", r.eventId())
                    .param("occurredAt", Timestamp.from(r.occurredAt())).param("type", r.type())
                    .param("requestId", r.requestId()).param("traceId", r.traceId()).param("subject", r.subjectId())
                    .param("actor", r.actorId()).param("client", r.clientId()).param("purpose", r.purpose())
                    .param("channel", r.channel()).param("tool", r.toolName()).param("grant", r.grantId())
                    .param("queryHash", r.queryHash()).param("space", r.spaceId()).param("document", r.documentId())
                    .param("version", r.versionId()).param("chunk", r.chunkId())
                    .param("classification", r.classification()).param("rank", r.rank()).param("score", r.score())
                    .param("denial", r.denialReason()).param("prevHash", c.prevHash()).param("hash", c.hash())
                    .update();
        }
        jdbc.sql("""
                UPDATE trace_chain_head SET last_seq = :seq, last_hash = :hash, updated_at = :at
                WHERE tenant_id = :tenant
                """)
                .param("seq", newHead.lastSeq()).param("hash", newHead.lastHash())
                .param("at", Timestamp.from(newHead.updatedAt())).param("tenant", newHead.tenantId()).update();
    }

    @Override
    public List<ChainedRecord> chainSlice(String tenantId, long afterSeq, int limit) {
        return jdbc.sql("SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND seq > :after ORDER BY seq LIMIT :limit")
                .param("tenant", tenantId).param("after", afterSeq).param("limit", limit)
                .query(JdbcTraceStore::chained).list();
    }

    @Override
    public List<ChainHead> heads() {
        return jdbc.sql("SELECT * FROM trace_chain_head ORDER BY tenant_id").query(JdbcTraceStore::head).list();
    }

    @Override
    public List<UsageRecord> retrievedByRequests(String tenantId, Collection<String> requestIds) {
        if (requestIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND type = 'RETRIEVED'
                AND request_id IN (:requests) ORDER BY seq
                """)
                .param("tenant", tenantId).param("requests", requestIds)
                .query((rs, n) -> record(rs)).list();
    }

    @Override
    public List<ChainedRecord> byDocument(String tenantId, String documentId, int limit) {
        return jdbc.sql("""
                SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND document_id = :document
                ORDER BY occurred_at DESC, seq DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("document", documentId).param("limit", limit)
                .query(JdbcTraceStore::chained).list();
    }

    @Override
    public List<ChainedRecord> bySubject(String tenantId, String subjectId, int limit) {
        return jdbc.sql("""
                SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND subject_id = :subject
                ORDER BY occurred_at DESC, seq DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("subject", subjectId).param("limit", limit)
                .query(JdbcTraceStore::chained).list();
    }

    @Override
    public List<ChainedRecord> byRequest(String tenantId, String requestId) {
        return jdbc.sql("SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND request_id = :request ORDER BY seq")
                .param("tenant", tenantId).param("request", requestId).query(JdbcTraceStore::chained).list();
    }

    @Override
    public int deleteOlderThan(Instant cutoff) {
        return jdbc.sql("DELETE FROM knowledge_usage WHERE occurred_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff)).update();
    }

    private static ChainHead head(ResultSet rs, int row) throws SQLException {
        return new ChainHead(rs.getString("tenant_id"), rs.getLong("last_seq"), rs.getString("last_hash"),
                rs.getTimestamp("updated_at").toInstant());
    }

    private static ChainedRecord chained(ResultSet rs, int row) throws SQLException {
        return new ChainedRecord(record(rs), rs.getLong("seq"), rs.getString("prev_hash"), rs.getString("hash"));
    }

    private static UsageRecord record(ResultSet rs) throws SQLException {
        return new UsageRecord(rs.getString("tenant_id"), rs.getString("event_id"),
                rs.getTimestamp("occurred_at").toInstant(), rs.getString("type"), rs.getString("request_id"),
                rs.getString("trace_id"), rs.getString("subject_id"), rs.getString("actor_id"),
                rs.getString("client_id"), rs.getString("purpose"), rs.getString("channel"),
                rs.getString("tool_name"), rs.getString("grant_id"), rs.getString("query_hash"),
                rs.getString("space_id"), rs.getString("document_id"), rs.getString("version_id"),
                rs.getString("chunk_id"), integer(rs, "classification"), integer(rs, "rank"), real(rs, "score"),
                rs.getString("denial_reason"));
    }

    private static @Nullable Integer integer(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static @Nullable Float real(ResultSet rs, String column) throws SQLException {
        float value = rs.getFloat(column);
        return rs.wasNull() ? null : value;
    }
}
