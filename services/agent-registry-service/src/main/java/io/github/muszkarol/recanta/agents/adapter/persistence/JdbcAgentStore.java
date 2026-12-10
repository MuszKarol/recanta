package io.github.muszkarol.recanta.agents.adapter.persistence;

import io.github.muszkarol.recanta.agents.application.AgentStore;
import io.github.muszkarol.recanta.agents.domain.Agent;
import io.github.muszkarol.recanta.agents.domain.AgentStatus;
import java.net.URI;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcAgentStore implements AgentStore {

    private static final String COLUMNS =
            "tenant_id, agent_id, name, owner_id, purposes, status, webhook_url, version, created_at, updated_at";

    private final JdbcClient jdbc;

    public JdbcAgentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Agent> find(String tenantId, String agentId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM agent WHERE tenant_id = ? AND agent_id = ?")
                .params(tenantId, agentId).query((rs, n) -> map(rs)).optional();
    }

    @Override
    public List<Agent> list(String tenantId, @Nullable AgentStatus status, @Nullable String ownerId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM agent WHERE tenant_id = :tenant"
                        + " AND (CAST(:status AS TEXT) IS NULL OR status = :status)"
                        + " AND (CAST(:owner AS TEXT) IS NULL OR owner_id = :owner) ORDER BY agent_id")
                .param("tenant", tenantId).param("status", status == null ? null : status.name())
                .param("owner", ownerId).query((rs, n) -> map(rs)).list();
    }

    @Override
    public void insert(Agent a) {
        jdbc.sql("INSERT INTO agent (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")
                .params(a.tenantId(), a.agentId(), a.name(), a.ownerId(), a.purposes().toArray(String[]::new),
                        a.status().name(), url(a), a.version(), Timestamp.from(a.createdAt()),
                        Timestamp.from(a.updatedAt()))
                .update();
    }

    @Override
    public boolean update(Agent a) {
        return jdbc.sql("UPDATE agent SET name = ?, owner_id = ?, purposes = ?, status = ?, webhook_url = ?,"
                        + " version = ?, updated_at = ? WHERE tenant_id = ? AND agent_id = ? AND version = ?")
                .params(a.name(), a.ownerId(), a.purposes().toArray(String[]::new), a.status().name(), url(a),
                        a.version(), Timestamp.from(a.updatedAt()), a.tenantId(), a.agentId(), a.version() - 1)
                .update() == 1;
    }

    private static @Nullable String url(Agent a) {
        return a.webhookUrl() == null ? null : a.webhookUrl().toString();
    }

    private static Agent map(ResultSet rs) throws SQLException {
        Array purposes = rs.getArray("purposes");
        String webhook = rs.getString("webhook_url");
        return new Agent(rs.getString("tenant_id"), rs.getString("agent_id"), rs.getString("name"),
                rs.getString("owner_id"), List.of((String[]) purposes.getArray()),
                AgentStatus.valueOf(rs.getString("status")), webhook == null ? null : URI.create(webhook),
                rs.getLong("version"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
