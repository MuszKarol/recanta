package io.github.muszkarol.recanta.ledger.retrieval;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcRetrievalStore implements RetrievalStore {

    private final JdbcClient jdbc;

    public JdbcRetrievalStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(List<Retrieval> retrievals) {
        for (Retrieval r : retrievals) {
            jdbc.sql("""
                    INSERT INTO retrieval (tenant_id, request_id, chunk_id, subject_id, agent_id, retrieved_at)
                    VALUES (:tenant, :request, :chunk, :subject, :agent, :at)
                    ON CONFLICT (tenant_id, request_id, chunk_id) DO NOTHING
                    """)
                    .param("tenant", r.tenantId()).param("request", r.requestId())
                    .param("chunk", r.chunkId() == null ? "" : r.chunkId())
                    .param("subject", r.subjectId()).param("agent", r.agentId())
                    .param("at", Timestamp.from(r.retrievedAt()))
                    .update();
        }
    }

    @Override
    public List<Retrieval> byRequests(String tenantId, Collection<String> requestIds) {
        if (requestIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT * FROM retrieval WHERE tenant_id = :tenant AND request_id IN (:requests)
                ORDER BY retrieved_at, request_id, chunk_id
                """)
                .param("tenant", tenantId).param("requests", requestIds)
                .query((rs, n) -> {
                    String chunk = rs.getString("chunk_id");
                    return new Retrieval(rs.getString("tenant_id"), rs.getString("request_id"),
                            rs.getString("subject_id"), rs.getString("agent_id"), chunk.isEmpty() ? null : chunk,
                            rs.getTimestamp("retrieved_at").toInstant());
                })
                .list();
    }

    @Override
    public int purgeBefore(Instant cutoff) {
        return jdbc.sql("DELETE FROM retrieval WHERE retrieved_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff)).update();
    }
}
