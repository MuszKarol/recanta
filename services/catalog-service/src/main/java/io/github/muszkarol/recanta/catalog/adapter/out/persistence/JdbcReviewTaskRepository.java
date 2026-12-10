package io.github.muszkarol.recanta.catalog.adapter.out.persistence;

import io.github.muszkarol.recanta.catalog.application.port.out.ReviewTaskRepository;
import io.github.muszkarol.recanta.catalog.domain.ReviewDecision;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcReviewTaskRepository implements ReviewTaskRepository {

    private static final TypeReference<List<ReviewDecision>> DECISIONS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcReviewTaskRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void save(ReviewTask t) {
        jdbc.sql("""
                INSERT INTO review_task (id, tenant_id, space_id, document_id, version_id, submitted_by,
                    required_approvals, status, decisions, created_at, due_at)
                VALUES (:id, :tenant, :space, :doc, :version, :by, :required, :status, CAST(:decisions AS JSONB),
                    :createdAt, :dueAt)
                ON CONFLICT (id) DO UPDATE SET status = EXCLUDED.status, decisions = EXCLUDED.decisions
                """)
                .param("id", t.id()).param("tenant", t.tenantId()).param("space", t.spaceId())
                .param("doc", t.documentId()).param("version", t.versionId()).param("by", t.submittedBy())
                .param("required", t.requiredApprovals()).param("status", t.status().name())
                .param("decisions", json.writeValueAsString(t.decisions()))
                .param("createdAt", Timestamp.from(t.createdAt())).param("dueAt", Timestamp.from(t.dueAt()))
                .update();
    }

    @Override
    public Optional<ReviewTask> findTask(String tenantId, String taskId) {
        return jdbc.sql("SELECT * FROM review_task WHERE tenant_id = :tenant AND id = :id")
                .param("tenant", tenantId).param("id", taskId)
                .query(this::map).optional();
    }

    @Override
    public List<ReviewTask> findOpen(String tenantId, Collection<String> spaceIds) {
        if (spaceIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT * FROM review_task WHERE tenant_id = :tenant AND status = 'OPEN' AND space_id IN (:spaces)
                ORDER BY due_at
                """)
                .param("tenant", tenantId).param("spaces", spaceIds)
                .query(this::map).list();
    }

    private ReviewTask map(ResultSet rs, int row) throws SQLException {
        return new ReviewTask(rs.getString("id"), rs.getString("tenant_id"), rs.getString("space_id"),
                rs.getString("document_id"), rs.getString("version_id"), rs.getString("submitted_by"),
                rs.getInt("required_approvals"), ReviewTask.Status.valueOf(rs.getString("status")),
                json.readValue(rs.getString("decisions"), DECISIONS),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("due_at").toInstant());
    }
}
