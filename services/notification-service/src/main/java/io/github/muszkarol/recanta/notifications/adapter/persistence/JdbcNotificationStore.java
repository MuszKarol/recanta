package io.github.muszkarol.recanta.notifications.adapter.persistence;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.notifications.application.NotificationPorts;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateStatus;
import io.github.muszkarol.recanta.notifications.domain.TemplateText;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public class JdbcNotificationStore implements NotificationPorts.TemplateStore, NotificationPorts.DispatchStore,
        NotificationPorts.ReadStore {

    private static final TypeReference<Map<String, String>> VALUES = new TypeReference<>() {};
    private static final String DISPATCH = """
            dispatch_id, tenant_id, notification_id, recall_id, recipient_id, kind, recall_type, severity,
            template_values, status, channel, attempts, next_attempt_at, last_error, created_at, completed_at""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public JdbcNotificationStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // Templates

    @Override
    public void save(Template t) {
        jdbc.sql("""
                INSERT INTO notification_template (template_id, tenant_id, recall_type, version, subject, body,
                    status, author_id, created_at, approver_id, approved_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (template_id) DO UPDATE SET status = EXCLUDED.status,
                    approver_id = EXCLUDED.approver_id, approved_at = EXCLUDED.approved_at
                """)
                .params(t.templateId(), t.tenantId(), t.recallType().name(), t.version(), t.text().subject(),
                        t.text().body(), t.status().name(), t.authorId(), ts(t.createdAt()), t.approverId(),
                        ts(t.approvedAt()))
                .update();
    }

    @Override
    public Optional<Template> find(String tenantId, String templateId) {
        return jdbc.sql("SELECT * FROM notification_template WHERE tenant_id = ? AND template_id = ?")
                .params(tenantId, templateId).query(JdbcNotificationStore::template).optional();
    }

    @Override
    public Optional<Template> approved(String tenantId, RecallType type) {
        return jdbc.sql("""
                SELECT * FROM notification_template WHERE tenant_id = ? AND recall_type = ? AND status = 'APPROVED'
                """)
                .params(tenantId, type.name()).query(JdbcNotificationStore::template).optional();
    }

    @Override
    public List<Template> list(String tenantId) {
        return jdbc.sql("SELECT * FROM notification_template WHERE tenant_id = ? ORDER BY recall_type, version DESC")
                .params(tenantId).query(JdbcNotificationStore::template).list();
    }

    @Override
    public int nextVersion(String tenantId, RecallType type) {
        return jdbc.sql("""
                SELECT COALESCE(MAX(version), 0) + 1 FROM notification_template
                WHERE tenant_id = ? AND recall_type = ?
                """)
                .params(tenantId, type.name()).query(Integer.class).single();
    }

    // Dispatches

    @Override
    public boolean insert(Dispatch d) {
        return jdbc.sql("""
                INSERT INTO notification_dispatch (dispatch_id, tenant_id, notification_id, recall_id, recipient_id,
                    kind, recall_type, severity, template_values, status, channel, attempts, next_attempt_at,
                    last_error, created_at, completed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSONB), ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (notification_id, kind) DO NOTHING
                """)
                .params(d.dispatchId(), d.tenantId(), d.notificationId(), d.recallId(), d.recipientId(),
                        d.kind().name(), d.recallType().name(), d.severity().name(), json.writeValueAsString(d.values()),
                        d.status().name(), name(d.channel()), d.attempts(), ts(d.nextAttemptAt()), d.lastError(),
                        ts(d.createdAt()), ts(d.completedAt()))
                .update() == 1;
    }

    @Override
    public List<Dispatch> claimDue(Instant now, Duration lease, int limit) {
        return jdbc.sql("""
                UPDATE notification_dispatch SET lease_until = ?
                WHERE dispatch_id IN (
                    SELECT dispatch_id FROM notification_dispatch
                    WHERE status = 'PENDING' AND next_attempt_at <= ? AND (lease_until IS NULL OR lease_until < ?)
                    ORDER BY next_attempt_at LIMIT ? FOR UPDATE SKIP LOCKED)
                RETURNING\s""" + DISPATCH)
                .params(ts(now.plus(lease)), ts(now), ts(now), limit)
                .query(this::dispatch).list();
    }

    @Override
    public boolean save(Dispatch d) {
        return jdbc.sql("""
                UPDATE notification_dispatch SET status = ?, channel = ?, attempts = ?, next_attempt_at = ?,
                    last_error = ?, completed_at = ?, lease_until = NULL
                WHERE dispatch_id = ? AND status = 'PENDING'
                """)
                .params(d.status().name(), name(d.channel()), d.attempts(), ts(d.nextAttemptAt()), d.lastError(),
                        ts(d.completedAt()), d.dispatchId())
                .update() == 1;
    }

    @Override
    public Optional<Dispatch> firstFor(String notificationId) {
        return jdbc.sql("SELECT " + DISPATCH + " FROM notification_dispatch WHERE notification_id = ? "
                        + "ORDER BY created_at LIMIT 1")
                .params(notificationId).query(this::dispatch).optional();
    }

    @Override
    public List<Dispatch> forRecall(String tenantId, String recallId) {
        return jdbc.sql("SELECT " + DISPATCH + " FROM notification_dispatch WHERE tenant_id = ? AND recall_id = ? "
                        + "ORDER BY created_at, dispatch_id")
                .params(tenantId, recallId).query(this::dispatch).list();
    }

    // Reads

    @Override
    public boolean markRead(String tenantId, String notificationId, Instant at) {
        return jdbc.sql("""
                INSERT INTO notification_read (notification_id, tenant_id, read_at) VALUES (?, ?, ?)
                ON CONFLICT (notification_id) DO NOTHING
                """)
                .params(notificationId, tenantId, ts(at)).update() == 1;
    }

    @Override
    public boolean isRead(String notificationId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM notification_read WHERE notification_id = ?)")
                .params(notificationId).query(Boolean.class).single();
    }

    private static Template template(ResultSet rs, int row) throws SQLException {
        return new Template(rs.getString("template_id"), rs.getString("tenant_id"),
                RecallType.valueOf(rs.getString("recall_type")), rs.getInt("version"),
                new TemplateText(rs.getString("subject"), rs.getString("body")),
                TemplateStatus.valueOf(rs.getString("status")), rs.getString("author_id"),
                rs.getTimestamp("created_at").toInstant(), rs.getString("approver_id"), instant(rs, "approved_at"));
    }

    private Dispatch dispatch(ResultSet rs, int row) throws SQLException {
        String channel = rs.getString("channel");
        return new Dispatch(rs.getString("dispatch_id"), rs.getString("tenant_id"), rs.getString("notification_id"),
                rs.getString("recall_id"), rs.getString("recipient_id"),
                NotificationKind.valueOf(rs.getString("kind")), RecallType.valueOf(rs.getString("recall_type")),
                Severity.valueOf(rs.getString("severity")), json.readValue(rs.getString("template_values"), VALUES),
                DispatchStatus.valueOf(rs.getString("status")),
                channel == null ? null : NotificationChannel.valueOf(channel), rs.getInt("attempts"),
                rs.getTimestamp("next_attempt_at").toInstant(), rs.getString("last_error"),
                rs.getTimestamp("created_at").toInstant(), instant(rs, "completed_at"));
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }

    private static @Nullable Timestamp ts(@Nullable Instant at) {
        return at == null ? null : Timestamp.from(at);
    }

    private static @Nullable String name(@Nullable Enum<?> value) {
        return value == null ? null : value.name();
    }
}
