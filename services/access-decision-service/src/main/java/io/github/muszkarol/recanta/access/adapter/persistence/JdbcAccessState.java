package io.github.muszkarol.recanta.access.adapter.persistence;

import io.github.muszkarol.recanta.access.application.port.AccessState;
import io.github.muszkarol.recanta.access.domain.GrantView;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAccessState implements AccessState {

    private final JdbcClient jdbc;

    JdbcAccessState(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<GrantView> grants(String tenantId, String agentId) {
        return jdbc.sql("SELECT * FROM grant_copy WHERE tenant_id = :tenant AND agent_id = :agent ORDER BY grant_id")
                .param("tenant", tenantId).param("agent", agentId).query(JdbcAccessState::grant).list();
    }

    @Override
    public void saveGrant(GrantView g) {
        jdbc.sql("""
                INSERT INTO grant_copy (grant_id, tenant_id, agent_id, space_ids, purposes, max_level, anonymization,
                    allowed_models, max_chunks, expires_at, status, status_reason, updated_at)
                VALUES (:id, :tenant, :agent, :spaces, :purposes, :maxLevel, :anonymization, :models, :maxChunks,
                    :expiresAt, :status, :reason, :updatedAt)
                ON CONFLICT (grant_id) DO UPDATE SET status = EXCLUDED.status, status_reason = EXCLUDED.status_reason,
                    updated_at = EXCLUDED.updated_at
                WHERE grant_copy.updated_at <= EXCLUDED.updated_at
                """)
                .param("id", g.id()).param("tenant", g.tenantId()).param("agent", g.agentId())
                .param("spaces", array(g.spaceIds())).param("purposes", array(g.purposes()))
                .param("maxLevel", g.maxLevel()).param("anonymization", g.anonymization())
                .param("models", array(g.allowedModels())).param("maxChunks", g.maxChunks())
                .param("expiresAt", Timestamp.from(g.expiresAt())).param("status", g.status())
                .param("reason", g.statusReason()).param("updatedAt", Timestamp.from(g.updatedAt()))
                .update();
    }

    @Override
    public Optional<String> agentStatus(String tenantId, String agentId) {
        return jdbc.sql("SELECT status FROM agent_state WHERE tenant_id = :tenant AND agent_id = :agent")
                .param("tenant", tenantId).param("agent", agentId).query(String.class).optional();
    }

    @Override
    public void saveAgent(String tenantId, String agentId, String status, long version) {
        jdbc.sql("""
                INSERT INTO agent_state (tenant_id, agent_id, status, version) VALUES (:tenant, :agent, :status, :version)
                ON CONFLICT (tenant_id, agent_id) DO UPDATE SET status = EXCLUDED.status, version = EXCLUDED.version
                WHERE agent_state.version < EXCLUDED.version
                """)
                .param("tenant", tenantId).param("agent", agentId).param("status", status).param("version", version)
                .update();
    }

    @Override
    public Set<String> frozenSpaces(String tenantId, Collection<String> spaceIds) {
        if (spaceIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql("SELECT space_id FROM frozen_space WHERE tenant_id = :tenant AND space_id IN (:spaces)")
                .param("tenant", tenantId).param("spaces", List.copyOf(spaceIds)).query(String.class).list());
    }

    @Override
    public void setFrozen(String tenantId, String spaceId, boolean frozen, String reason, Instant at) {
        if (frozen) {
            jdbc.sql("""
                    INSERT INTO frozen_space (tenant_id, space_id, reason, frozen_at) VALUES (:tenant, :space, :reason, :at)
                    ON CONFLICT (tenant_id, space_id) DO NOTHING
                    """)
                    .param("tenant", tenantId).param("space", spaceId).param("reason", reason)
                    .param("at", Timestamp.from(at)).update();
        } else {
            jdbc.sql("DELETE FROM frozen_space WHERE tenant_id = :tenant AND space_id = :space")
                    .param("tenant", tenantId).param("space", spaceId).update();
        }
    }

    @Override
    public Optional<PublishedDocument> document(String tenantId, String documentId) {
        return jdbc.sql("SELECT * FROM published_document WHERE tenant_id = :tenant AND document_id = :id")
                .param("tenant", tenantId).param("id", documentId)
                .query((rs, row) -> new PublishedDocument(rs.getString("tenant_id"), rs.getString("document_id"),
                        rs.getString("space_id"), rs.getString("version_id"), rs.getInt("classification"),
                        rs.getTimestamp("published_at").toInstant()))
                .optional();
    }

    @Override
    public void saveDocument(PublishedDocument d) {
        jdbc.sql("""
                INSERT INTO published_document (tenant_id, document_id, space_id, version_id, classification,
                    published_at)
                VALUES (:tenant, :id, :space, :version, :classification, :at)
                ON CONFLICT (tenant_id, document_id) DO UPDATE SET space_id = EXCLUDED.space_id,
                    version_id = EXCLUDED.version_id, classification = EXCLUDED.classification,
                    published_at = EXCLUDED.published_at
                WHERE published_document.published_at <= EXCLUDED.published_at
                """)
                .param("tenant", d.tenantId()).param("id", d.documentId()).param("space", d.spaceId())
                .param("version", d.versionId()).param("classification", d.classification())
                .param("at", Timestamp.from(d.publishedAt())).update();
    }

    private static String[] array(Collection<String> values) {
        return values.stream().sorted().toArray(String[]::new);
    }

    private static Set<String> set(Array array) throws SQLException {
        return Set.copyOf(Arrays.asList((String[]) array.getArray()));
    }

    private static GrantView grant(ResultSet rs, int row) throws SQLException {
        return new GrantView(rs.getString("grant_id"), rs.getString("tenant_id"), rs.getString("agent_id"),
                set(rs.getArray("space_ids")), set(rs.getArray("purposes")), rs.getInt("max_level"),
                rs.getString("anonymization"), set(rs.getArray("allowed_models")), rs.getInt("max_chunks"),
                rs.getTimestamp("expires_at").toInstant(), rs.getString("status"), rs.getString("status_reason"),
                rs.getTimestamp("updated_at").toInstant());
    }
}
