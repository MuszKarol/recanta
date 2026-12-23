package io.github.muszkarol.recanta.grants.adapter.persistence;

import io.github.muszkarol.recanta.grants.application.port.out.AgentDirectory;
import io.github.muszkarol.recanta.grants.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.grants.domain.Anonymization;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcGrantStore implements GrantRepository, AgentDirectory {

    private final JdbcClient jdbc;

    JdbcGrantStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Grant g) {
        jdbc.sql("""
                INSERT INTO agent_grant (grant_id, tenant_id, agent_id, space_ids, purposes, max_level, anonymization,
                    allowed_models, max_chunks, expires_at, status, requested_by, approvals, status_reason, renewal_of,
                    created_at, updated_at)
                VALUES (:id, :tenant, :agent, :spaces, :purposes, :maxLevel, :anonymization, :models, :maxChunks,
                    :expiresAt, :status, :requestedBy, :approvals, :reason, :renewalOf, :createdAt, :updatedAt)
                ON CONFLICT (grant_id) DO UPDATE SET status = EXCLUDED.status, approvals = EXCLUDED.approvals,
                    status_reason = EXCLUDED.status_reason, updated_at = EXCLUDED.updated_at
                """)
                .param("id", g.id()).param("tenant", g.tenantId()).param("agent", g.agentId())
                .param("spaces", array(g.spaceIds())).param("purposes", array(g.purposes()))
                .param("maxLevel", g.maxLevel()).param("anonymization", g.anonymization().name())
                .param("models", array(g.allowedModels())).param("maxChunks", g.maxChunks())
                .param("expiresAt", Timestamp.from(g.expiresAt())).param("status", g.status().name())
                .param("requestedBy", g.requestedBy()).param("approvals", g.approvals().toArray(String[]::new))
                .param("reason", g.statusReason()).param("renewalOf", g.renewalOf())
                .param("createdAt", Timestamp.from(g.createdAt())).param("updatedAt", Timestamp.from(g.updatedAt()))
                .update();
    }

    @Override
    public Optional<Grant> find(String tenantId, String grantId) {
        return jdbc.sql("SELECT * FROM agent_grant WHERE tenant_id = :tenant AND grant_id = :id")
                .param("tenant", tenantId).param("id", grantId).query(JdbcGrantStore::grant).optional();
    }

    @Override
    public List<Grant> findByAgent(String tenantId, String agentId) {
        return jdbc.sql("SELECT * FROM agent_grant WHERE tenant_id = :tenant AND agent_id = :agent ORDER BY created_at")
                .param("tenant", tenantId).param("agent", agentId).query(JdbcGrantStore::grant).list();
    }

    @Override
    public List<Grant> list(String tenantId, @Nullable GrantStatus status, int limit) {
        return jdbc.sql("""
                SELECT * FROM agent_grant WHERE tenant_id = :tenant AND (CAST(:status AS VARCHAR) IS NULL
                    OR status = :status) ORDER BY created_at DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("status", status == null ? null : status.name())
                .param("limit", limit).query(JdbcGrantStore::grant).list();
    }

    @Override
    public List<Grant> expired(Instant now, int limit) {
        return jdbc.sql("""
                SELECT * FROM agent_grant WHERE status IN ('PENDING', 'ACTIVE', 'SUSPENDED') AND expires_at <= :now
                ORDER BY expires_at LIMIT :limit FOR UPDATE SKIP LOCKED
                """)
                .param("now", Timestamp.from(now)).param("limit", limit).query(JdbcGrantStore::grant).list();
    }

    @Override
    public Optional<RegisteredAgent> agent(String tenantId, String agentId) {
        return jdbc.sql("SELECT * FROM registered_agent WHERE tenant_id = :tenant AND agent_id = :agent")
                .param("tenant", tenantId).param("agent", agentId)
                .query((rs, row) -> new RegisteredAgent(rs.getString("tenant_id"), rs.getString("agent_id"),
                        rs.getString("owner_id"), Set.copyOf(list(rs.getArray("purposes"))), rs.getString("status"),
                        rs.getLong("version")))
                .optional();
    }

    @Override
    public boolean saveIfNewer(RegisteredAgent a) {
        return jdbc.sql("""
                INSERT INTO registered_agent (tenant_id, agent_id, owner_id, purposes, status, version)
                VALUES (:tenant, :agent, :owner, :purposes, :status, :version)
                ON CONFLICT (tenant_id, agent_id) DO UPDATE SET owner_id = EXCLUDED.owner_id,
                    purposes = EXCLUDED.purposes, status = EXCLUDED.status, version = EXCLUDED.version
                WHERE registered_agent.version < EXCLUDED.version
                """)
                .param("tenant", a.tenantId()).param("agent", a.agentId()).param("owner", a.ownerId())
                .param("purposes", array(a.purposes())).param("status", a.status()).param("version", a.version())
                .update() > 0;
    }

    private static String[] array(Collection<String> values) {
        return values.stream().sorted().toArray(String[]::new);
    }

    private static List<String> list(Array array) throws SQLException {
        return Arrays.asList((String[]) array.getArray());
    }

    private static Grant grant(ResultSet rs, int row) throws SQLException {
        return new Grant(rs.getString("grant_id"), rs.getString("tenant_id"), rs.getString("agent_id"),
                Set.copyOf(list(rs.getArray("space_ids"))), Set.copyOf(list(rs.getArray("purposes"))),
                rs.getInt("max_level"), Anonymization.valueOf(rs.getString("anonymization")),
                Set.copyOf(list(rs.getArray("allowed_models"))), rs.getInt("max_chunks"),
                rs.getTimestamp("expires_at").toInstant(), GrantStatus.valueOf(rs.getString("status")),
                rs.getString("requested_by"), list(rs.getArray("approvals")), rs.getString("status_reason"),
                rs.getString("renewal_of"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
