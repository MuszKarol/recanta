package io.github.muszkarol.recanta.retrieval.adapter.out.persistence;

import io.github.muszkarol.recanta.retrieval.application.port.out.ChunkHit;
import io.github.muszkarol.recanta.retrieval.application.port.out.ChunkSearch;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reads the {@code chunk_vector} table owned by indexing-service; filters run in SQL, never after the fact only. */
public class JdbcChunkSearch implements ChunkSearch {

    private static final String COLUMNS = """
            chunk_id, space_id, document_id, version_id, position, classification, status, title, content""";

    private final JdbcClient jdbc;

    public JdbcChunkSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ChunkHit> dense(String tenantId, Map<String, Integer> levelBySpace, float[] vector, int limit) {
        return dense(tenantId, levelBySpace, List.of(), vector, limit);
    }

    @Override
    public List<ChunkHit> dense(String tenantId, Map<String, Integer> levelBySpace, Collection<String> versionIds,
            float[] vector, int limit) {
        if (levelBySpace.isEmpty()) {
            return List.of();
        }
        Map<String, Object> params = new HashMap<>();
        String filter = scopeFilter(levelBySpace, params) + versionFilter(versionIds, params);
        params.put("tenant", tenantId);
        params.put("vector", vectorLiteral(vector));
        params.put("limit", limit);
        return jdbc.sql("SELECT " + COLUMNS + ", 1 - (embedding <=> CAST(:vector AS vector)) AS score"
                + " FROM chunk_vector WHERE tenant_id = :tenant AND status = 'PUBLISHED' AND " + filter
                + " ORDER BY embedding <=> CAST(:vector AS vector) LIMIT :limit")
                .params(params).query(JdbcChunkSearch::map).list();
    }

    @Override
    public List<ChunkHit> sparse(String tenantId, Map<String, Integer> levelBySpace, String query, int limit) {
        return sparse(tenantId, levelBySpace, List.of(), query, limit);
    }

    @Override
    public List<ChunkHit> sparse(String tenantId, Map<String, Integer> levelBySpace, Collection<String> versionIds,
            String query, int limit) {
        if (levelBySpace.isEmpty() || query.isBlank()) {
            return List.of();
        }
        Map<String, Object> params = new HashMap<>();
        String filter = scopeFilter(levelBySpace, params) + versionFilter(versionIds, params);
        params.put("tenant", tenantId);
        params.put("query", query);
        params.put("limit", limit);
        return jdbc.sql("SELECT " + COLUMNS + ", ts_rank(tsv, plainto_tsquery('simple', :query)) AS score"
                + " FROM chunk_vector WHERE tenant_id = :tenant AND status = 'PUBLISHED' AND " + filter
                + " AND tsv @@ plainto_tsquery('simple', :query) ORDER BY score DESC, chunk_id LIMIT :limit")
                .params(params).query(JdbcChunkSearch::map).list();
    }

    @Override
    public List<ChunkHit> publishedChunks(String tenantId, String documentId, @Nullable String versionId) {
        String versionFilter = versionId == null ? "" : " AND version_id = :version";
        var spec = jdbc.sql("SELECT " + COLUMNS + ", 1.0 AS score FROM chunk_vector"
                + " WHERE tenant_id = :tenant AND document_id = :document AND status = 'PUBLISHED'" + versionFilter
                + " ORDER BY position")
                .param("tenant", tenantId).param("document", documentId);
        if (versionId != null) {
            spec = spec.param("version", versionId);
        }
        return spec.query(JdbcChunkSearch::map).list();
    }

    /** One clause per distinct level: {@code (space_id IN (...) AND classification <= level)}. */
    static String scopeFilter(Map<String, Integer> levelBySpace, Map<String, Object> params) {
        Map<Integer, List<String>> byLevel = new TreeMap<>();
        levelBySpace.forEach((space, level) -> byLevel.computeIfAbsent(level, l -> new ArrayList<>()).add(space));
        List<String> clauses = new ArrayList<>();
        int i = 0;
        for (Map.Entry<Integer, List<String>> e : byLevel.entrySet()) {
            params.put("spaces" + i, e.getValue());
            params.put("level" + i, e.getKey());
            clauses.add("(space_id IN (:spaces" + i + ") AND classification <= :level" + i + ")");
            i++;
        }
        return "(" + String.join(" OR ", clauses) + ")";
    }

    private static String versionFilter(Collection<String> versionIds, Map<String, Object> params) {
        if (versionIds.isEmpty()) {
            return "";
        }
        params.put("versions", List.copyOf(versionIds));
        return " AND version_id IN (:versions)";
    }

    static String vectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    private static ChunkHit map(ResultSet rs, int row) throws SQLException {
        return new ChunkHit(rs.getString("chunk_id"), rs.getString("space_id"), rs.getString("document_id"),
                rs.getString("version_id"), rs.getInt("position"), rs.getInt("classification"),
                rs.getString("status"), rs.getString("title"), rs.getString("content"), rs.getDouble("score"));
    }
}
