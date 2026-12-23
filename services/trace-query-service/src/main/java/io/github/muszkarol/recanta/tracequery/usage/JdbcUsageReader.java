package io.github.muszkarol.recanta.tracequery.usage;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcUsageReader implements UsageReader {

    private static final String AGENT = "COALESCE(actor_id, client_id, subject_id)";

    private final JdbcClient jdbc;

    public JdbcUsageReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<TraceRow> byDocument(String tenantId, String documentId, Set<String> spaces, int limit) {
        if (spaces.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND document_id = :document
                AND space_id IN (:spaces) ORDER BY occurred_at DESC, seq DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("document", documentId).param("spaces", spaces)
                .param("limit", limit)
                .query(JdbcUsageReader::row).list();
    }

    @Override
    public List<TraceRow> bySubject(String tenantId, String subjectId, int limit) {
        return jdbc.sql("""
                SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND subject_id = :subject
                ORDER BY occurred_at DESC, seq DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("subject", subjectId).param("limit", limit)
                .query(JdbcUsageReader::row).list();
    }

    @Override
    public List<TraceRow> byRequest(String tenantId, String requestId, Set<String> spaces) {
        return jdbc.sql("SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND request_id = :request AND "
                        + visible(spaces) + " ORDER BY seq")
                .param("tenant", tenantId).param("request", requestId).params(spaceParam(spaces))
                .query(JdbcUsageReader::row).list();
    }

    @Override
    public List<TraceRow> byAgent(String tenantId, String agentId, Set<String> spaces, int limit) {
        return jdbc.sql("SELECT * FROM knowledge_usage WHERE tenant_id = :tenant AND " + AGENT + " = :agent AND "
                        + visible(spaces) + " ORDER BY occurred_at DESC, seq DESC LIMIT :limit")
                .param("tenant", tenantId).param("agent", agentId).params(spaceParam(spaces))
                .param("limit", limit)
                .query(JdbcUsageReader::row).list();
    }

    @Override
    public UsageStats stats(String tenantId, Set<String> spaces, Instant from, Instant to, int top) {
        if (spaces.isEmpty()) {
            return UsageStats.empty(from, to);
        }
        String scope = """
                FROM knowledge_usage WHERE tenant_id = :tenant AND space_id IN (:spaces)
                AND occurred_at >= :from AND occurred_at < :to
                """;
        Map<String, Object> params = Map.of("tenant", tenantId, "spaces", spaces, "from", Timestamp.from(from),
                "to", Timestamp.from(to));
        Map<String, Long> byType = new LinkedHashMap<>();
        jdbc.sql("SELECT type, count(*) AS n " + scope + " GROUP BY type ORDER BY type").params(params)
                .query(rs -> {
                    byType.put(rs.getString("type"), rs.getLong("n"));
                });
        List<UsageStats.AgentUsage> agents = jdbc.sql("SELECT " + AGENT + " AS agent, "
                        + "count(DISTINCT request_id) AS requests, "
                        + "count(*) FILTER (WHERE type = 'RETRIEVED') AS retrieved, "
                        + "count(*) FILTER (WHERE type = 'CITED') AS cited "
                        + scope + " GROUP BY 1 ORDER BY retrieved DESC, agent LIMIT :top")
                .params(params).param("top", top)
                .query((rs, n) -> new UsageStats.AgentUsage(rs.getString("agent"), rs.getLong("requests"),
                        rs.getLong("retrieved"), rs.getLong("cited")))
                .list();
        List<UsageStats.DocumentUsage> documents = jdbc.sql("SELECT space_id, document_id, "
                        + "count(*) FILTER (WHERE type = 'RETRIEVED') AS retrieved, "
                        + "count(*) FILTER (WHERE type = 'CITED') AS cited "
                        + scope + " AND document_id IS NOT NULL GROUP BY 1, 2 "
                        + "ORDER BY retrieved DESC, document_id LIMIT :top")
                .params(params).param("top", top)
                .query((rs, n) -> new UsageStats.DocumentUsage(rs.getString("space_id"), rs.getString("document_id"),
                        rs.getLong("retrieved"), rs.getLong("cited")))
                .list();
        return new UsageStats(from, to, byType, agents, documents);
    }

    private static String visible(Set<String> spaces) {
        return spaces.isEmpty() ? "space_id IS NULL" : "(space_id IS NULL OR space_id IN (:spaces))";
    }

    private static Map<String, Object> spaceParam(Set<String> spaces) {
        return spaces.isEmpty() ? Map.of() : Map.of("spaces", spaces);
    }

    private static TraceRow row(ResultSet rs, int n) throws SQLException {
        UsageRow usage = new UsageRow(rs.getString("tenant_id"), rs.getString("event_id"),
                rs.getTimestamp("occurred_at").toInstant(), rs.getString("type"), rs.getString("request_id"),
                rs.getString("trace_id"), rs.getString("subject_id"), rs.getString("actor_id"),
                rs.getString("client_id"), rs.getString("purpose"), rs.getString("channel"),
                rs.getString("tool_name"), rs.getString("grant_id"), rs.getString("query_hash"),
                rs.getString("space_id"), rs.getString("document_id"), rs.getString("version_id"),
                rs.getString("chunk_id"), integer(rs, "classification"), integer(rs, "rank"), real(rs, "score"),
                rs.getString("denial_reason"));
        return new TraceRow(usage, rs.getLong("seq"), rs.getString("prev_hash"), rs.getString("hash"));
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
