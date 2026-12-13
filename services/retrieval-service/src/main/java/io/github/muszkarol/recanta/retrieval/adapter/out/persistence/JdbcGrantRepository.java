package io.github.muszkarol.recanta.retrieval.adapter.out.persistence;

import io.github.muszkarol.recanta.retrieval.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import io.github.muszkarol.recanta.retrieval.domain.GrantStatus;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcGrantRepository implements GrantRepository {

    private final JdbcClient jdbc;

    JdbcGrantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Grant g) {
        jdbc.sql("""
                INSERT INTO agent_grant (grant_id, tenant_id, agent_id, space_ids, purposes, max_level, anonymization,
                    allowed_models, max_chunks, expires_at, status, requested_by, approvals, status_reason,
                    created_at, updated_at)
                VALUES (:id, :tenant, :agent, :spaces, :purposes, :maxLevel, :anonymization, :models, :maxChunks,
                    :expiresAt, :status, :requestedBy, :approvals, :reason, :createdAt, :updatedAt)
                ON CONFLICT (grant_id) DO UPDATE SET status = EXCLUDED.status, approvals = EXCLUDED.approvals,
                    status_reason = EXCLUDED.status_reason, updated_at = EXCLUDED.updated_at
                WHERE agent_grant.updated_at <= EXCLUDED.updated_at
                """)
                .param("id", g.id()).param("tenant", g.tenantId()).param("agent", g.agentId())
                .param("spaces", array(g.spaceIds())).param("purposes", array(g.purposes()))
                .param("maxLevel", g.maxLevel()).param("anonymization", g.anonymization().name())
                .param("models", array(g.allowedModels())).param("maxChunks", g.maxChunks())
                .param("expiresAt", Timestamp.from(g.expiresAt())).param("status", g.status().name())
                .param("requestedBy", g.requestedBy()).param("approvals", g.approvals().toArray(String[]::new))
                .param("reason", g.statusReason())
                .param("createdAt", Timestamp.from(g.createdAt())).param("updatedAt", Timestamp.from(g.updatedAt()))
                .update();
    }

    @Override
    public Optional<Grant> findGrant(String tenantId, String grantId) {
        return jdbc.sql("SELECT * FROM agent_grant WHERE tenant_id = :tenant AND grant_id = :id")
                .param("tenant", tenantId).param("id", grantId).query(JdbcGrantRepository::map).optional();
    }

    @Override
    public List<Grant> findByAgent(String tenantId, String agentId) {
        return jdbc.sql("SELECT * FROM agent_grant WHERE tenant_id = :tenant AND agent_id = :agent ORDER BY created_at")
                .param("tenant", tenantId).param("agent", agentId).query(JdbcGrantRepository::map).list();
    }

    private static String[] array(Collection<String> values) {
        return values.stream().sorted().toArray(String[]::new);
    }

    private static List<String> list(Array array) throws SQLException {
        return Arrays.asList((String[]) array.getArray());
    }

    private static Grant map(ResultSet rs, int row) throws SQLException {
        return new Grant(rs.getString("grant_id"), rs.getString("tenant_id"), rs.getString("agent_id"),
                Set.copyOf(list(rs.getArray("space_ids"))), Set.copyOf(list(rs.getArray("purposes"))),
                rs.getInt("max_level"), Anonymization.valueOf(rs.getString("anonymization")),
                Set.copyOf(list(rs.getArray("allowed_models"))), rs.getInt("max_chunks"),
                rs.getTimestamp("expires_at").toInstant(), GrantStatus.valueOf(rs.getString("status")),
                rs.getString("requested_by"), list(rs.getArray("approvals")), rs.getString("status_reason"),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
    }
}
