package io.github.muszkarol.recanta.revocations.adapter.persistence;

import io.github.muszkarol.recanta.revocations.application.FeedPorts;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import io.github.muszkarol.recanta.revocations.domain.Endpoint;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcFeedStore implements FeedPorts.EndpointStore, FeedPorts.DeliveryStore, FeedPorts.SecretStore {

    private static final String DELIVERY = "delivery_id, tenant_id, revocation_id, agent_id, url, payload, status,"
            + " attempts, next_attempt_at, last_error, last_status_code, created_at, completed_at";

    private final JdbcClient jdbc;

    public JdbcFeedStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Endpoint> find(String tenantId, String agentId) {
        return jdbc.sql("SELECT webhook_url, active, version FROM agent_endpoint WHERE tenant_id = ? AND agent_id = ?")
                .params(tenantId, agentId)
                .query((rs, n) -> new Endpoint(tenantId, agentId, uri(rs.getString("webhook_url")),
                        rs.getBoolean("active"), rs.getLong("version")))
                .optional();
    }

    @Override
    public void upsertIfNewer(Endpoint e) {
        jdbc.sql("""
                INSERT INTO agent_endpoint (tenant_id, agent_id, webhook_url, active, version) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (tenant_id, agent_id) DO UPDATE
                SET webhook_url = EXCLUDED.webhook_url, active = EXCLUDED.active, version = EXCLUDED.version
                WHERE agent_endpoint.version < EXCLUDED.version
                """)
                .params(e.tenantId(), e.agentId(), e.url() == null ? null : e.url().toString(), e.active(),
                        e.version())
                .update();
    }

    @Override
    public boolean insertIfAbsent(Delivery d) {
        return jdbc.sql("INSERT INTO webhook_delivery (" + DELIVERY + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                        + " ON CONFLICT (tenant_id, revocation_id, agent_id) DO NOTHING")
                .params(d.deliveryId(), d.tenantId(), d.revocationId(), d.agentId(), d.url().toString(), d.payload(),
                        d.status().name(), d.attempts(), ts(d.nextAttemptAt()), d.lastError(), d.lastStatusCode(),
                        ts(d.createdAt()), ts(d.completedAt()))
                .update() == 1;
    }

    @Override
    public List<Delivery> claimDue(Instant now, Duration lease, int limit) {
        return jdbc.sql("""
                UPDATE webhook_delivery SET lease_until = ?
                WHERE delivery_id IN (
                    SELECT delivery_id FROM webhook_delivery
                    WHERE status = 'PENDING' AND next_attempt_at <= ? AND (lease_until IS NULL OR lease_until < ?)
                    ORDER BY next_attempt_at LIMIT ? FOR UPDATE SKIP LOCKED)
                RETURNING\s""" + DELIVERY)
                .params(ts(now.plus(lease)), ts(now), ts(now), limit)
                .query((rs, n) -> delivery(rs)).list();
    }

    @Override
    public boolean save(Delivery d) {
        return jdbc.sql("""
                UPDATE webhook_delivery SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ?,
                    last_status_code = ?, completed_at = ?, lease_until = NULL
                WHERE delivery_id = ? AND status = 'PENDING'
                """)
                .params(d.status().name(), d.attempts(), ts(d.nextAttemptAt()), d.lastError(), d.lastStatusCode(),
                        ts(d.completedAt()), d.deliveryId())
                .update() == 1;
    }

    @Override
    public boolean markAcked(String tenantId, String revocationId, String agentId, Instant at) {
        return jdbc.sql("""
                UPDATE webhook_delivery SET status = 'ACKED', completed_at = ?, lease_until = NULL
                WHERE tenant_id = ? AND revocation_id = ? AND agent_id = ? AND status <> 'ACKED'
                """)
                .params(ts(at), tenantId, revocationId, agentId).update() == 1;
    }

    @Override
    public List<Delivery> recent(String tenantId, String agentId, int limit) {
        return jdbc.sql("SELECT " + DELIVERY + " FROM webhook_delivery WHERE tenant_id = ? AND agent_id = ?"
                        + " ORDER BY created_at DESC LIMIT ?")
                .params(tenantId, agentId, limit).query((rs, n) -> delivery(rs)).list();
    }

    @Override
    public void add(String tenantId, String agentId, byte[] sealed, Instant createdAt) {
        jdbc.sql("INSERT INTO webhook_secret (tenant_id, agent_id, sealed, created_at) VALUES (?, ?, ?, ?)")
                .params(tenantId, agentId, sealed, ts(createdAt)).update();
    }

    @Override
    public void expireOthers(String tenantId, String agentId, Instant newestCreatedAt, Instant expiresAt) {
        jdbc.sql("""
                UPDATE webhook_secret SET expires_at = ?
                WHERE tenant_id = ? AND agent_id = ? AND created_at < ? AND (expires_at IS NULL OR expires_at > ?)
                """)
                .params(ts(expiresAt), tenantId, agentId, ts(newestCreatedAt), ts(expiresAt)).update();
    }

    @Override
    public List<FeedPorts.StoredSecret> valid(String tenantId, String agentId, Instant now) {
        return jdbc.sql("SELECT created_at, sealed FROM webhook_secret WHERE tenant_id = ? AND agent_id = ?"
                        + " AND (expires_at IS NULL OR expires_at > ?) ORDER BY created_at DESC")
                .params(tenantId, agentId, ts(now))
                .query((rs, n) -> new FeedPorts.StoredSecret(rs.getTimestamp("created_at").toInstant(),
                        rs.getBytes("sealed")))
                .list();
    }

    @Override
    public void reseal(String tenantId, String agentId, Instant createdAt, byte[] sealed) {
        jdbc.sql("UPDATE webhook_secret SET sealed = ? WHERE tenant_id = ? AND agent_id = ? AND created_at = ?")
                .params(sealed, tenantId, agentId, ts(createdAt)).update();
    }

    private static Delivery delivery(ResultSet rs) throws SQLException {
        int code = rs.getInt("last_status_code");
        Integer status = rs.wasNull() ? null : code;
        Timestamp completed = rs.getTimestamp("completed_at");
        return new Delivery(rs.getString("delivery_id"), rs.getString("tenant_id"), rs.getString("revocation_id"),
                rs.getString("agent_id"), URI.create(rs.getString("url")), rs.getString("payload"),
                DeliveryStatus.valueOf(rs.getString("status")), rs.getInt("attempts"),
                rs.getTimestamp("next_attempt_at").toInstant(), rs.getString("last_error"), status,
                rs.getTimestamp("created_at").toInstant(), completed == null ? null : completed.toInstant());
    }

    private static @Nullable URI uri(@Nullable String value) {
        return value == null ? null : URI.create(value);
    }

    private static @Nullable Timestamp ts(@Nullable Instant at) {
        return at == null ? null : Timestamp.from(at);
    }
}
