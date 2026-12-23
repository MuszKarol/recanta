package io.github.muszkarol.recanta.recall.adapter.out.persistence;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.domain.Approval;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationChannel;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import io.github.muszkarol.recanta.recall.domain.RevocationStatus;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public class JdbcRecallRepository implements RecallRepository {

    private static final TypeReference<List<Approval>> APPROVALS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public JdbcRecallRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void save(Recall r) {
        jdbc.sql("""
                INSERT INTO recall (recall_id, tenant_id, recall_type, severity, reason, scope, replacement_version_id,
                    opened_by, opened_at, awareness_at, status, impact_id, impact_hash, space_ids, approvals,
                    notifications_approved_by, closed_by, close_reason, updated_at)
                VALUES (:id, :tenant, :type, :severity, :reason, CAST(:scope AS JSONB), :replacement, :openedBy,
                    :openedAt, :awarenessAt, :status, :impactId, :impactHash, :spaces, CAST(:approvals AS JSONB),
                    :notificationsBy, :closedBy, :closeReason, :updatedAt)
                ON CONFLICT (recall_id) DO UPDATE SET status = EXCLUDED.status, impact_id = EXCLUDED.impact_id,
                    impact_hash = EXCLUDED.impact_hash, space_ids = EXCLUDED.space_ids,
                    approvals = EXCLUDED.approvals, notifications_approved_by = EXCLUDED.notifications_approved_by,
                    closed_by = EXCLUDED.closed_by, close_reason = EXCLUDED.close_reason,
                    updated_at = EXCLUDED.updated_at
                """)
                .param("id", r.recallId()).param("tenant", r.tenantId()).param("type", r.type().name())
                .param("severity", r.severity().name()).param("reason", r.reason())
                .param("scope", json.writeValueAsString(r.scope())).param("replacement", r.replacementVersionId())
                .param("openedBy", r.openedBy()).param("openedAt", ts(r.openedAt()))
                .param("awarenessAt", ts(r.awarenessAt())).param("status", r.status().name())
                .param("impactId", r.impactId()).param("impactHash", r.impactHash())
                .param("spaces", r.spaceIds().toArray(String[]::new))
                .param("approvals", json.writeValueAsString(r.approvals()))
                .param("notificationsBy", r.notificationsApprovedBy()).param("closedBy", r.closedBy())
                .param("closeReason", r.closeReason()).param("updatedAt", ts(r.updatedAt()))
                .update();
    }

    @Override
    public Optional<Recall> find(String tenantId, String recallId) {
        return jdbc.sql("SELECT * FROM recall WHERE tenant_id = :tenant AND recall_id = :id")
                .param("tenant", tenantId).param("id", recallId).query(this::recall).optional();
    }

    @Override
    public Optional<Recall> find(String recallId) {
        return jdbc.sql("SELECT * FROM recall WHERE recall_id = :id").param("id", recallId).query(this::recall)
                .optional();
    }

    @Override
    public List<Recall> list(String tenantId, @Nullable RecallStatus status, int limit) {
        return jdbc.sql("""
                SELECT * FROM recall WHERE tenant_id = :tenant AND (CAST(:status AS VARCHAR) IS NULL OR status = :status)
                ORDER BY opened_at DESC, recall_id DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("status", status == null ? null : status.name())
                .param("limit", limit).query(this::recall).list();
    }

    @Override
    public void save(Revocation v) {
        jdbc.sql("""
                INSERT INTO revocation (revocation_id, tenant_id, recall_id, agent_id, recall_type, severity,
                    document_id, version_ids, chunk_ids, replacement_version_id, issued_at, ack_deadline, status,
                    acked_at, removed_count)
                VALUES (:id, :tenant, :recall, :agent, :type, :severity, :document, :versions, :chunks, :replacement,
                    :issuedAt, :deadline, :status, :ackedAt, :removed)
                ON CONFLICT (revocation_id) DO UPDATE SET status = EXCLUDED.status, acked_at = EXCLUDED.acked_at,
                    removed_count = EXCLUDED.removed_count
                """)
                .param("id", v.revocationId()).param("tenant", v.tenantId()).param("recall", v.recallId())
                .param("agent", v.agentId()).param("type", v.type().name()).param("severity", v.severity().name())
                .param("document", v.documentId()).param("versions", v.versionIds().toArray(String[]::new))
                .param("chunks", v.chunkIds().toArray(String[]::new)).param("replacement", v.replacementVersionId())
                .param("issuedAt", ts(v.issuedAt())).param("deadline", ts(v.ackDeadline()))
                .param("status", v.status().name()).param("ackedAt", ts(v.ackedAt()))
                .param("removed", v.removedCount())
                .update();
    }

    @Override
    public Optional<Revocation> findRevocation(String tenantId, String revocationId) {
        return jdbc.sql("SELECT * FROM revocation WHERE tenant_id = :tenant AND revocation_id = :id")
                .param("tenant", tenantId).param("id", revocationId).query(JdbcRecallRepository::revocation)
                .optional();
    }

    @Override
    public List<Revocation> revocations(String recallId) {
        return jdbc.sql("SELECT * FROM revocation WHERE recall_id = :recall ORDER BY revocation_id")
                .param("recall", recallId).query(JdbcRecallRepository::revocation).list();
    }

    @Override
    public List<Revocation> revocationsForAgent(String tenantId, String agentId, @Nullable String afterId,
            int limit) {
        return jdbc.sql("""
                SELECT * FROM revocation WHERE tenant_id = :tenant AND agent_id = :agent
                    AND (CAST(:after AS VARCHAR) IS NULL OR revocation_id > :after)
                ORDER BY revocation_id LIMIT :limit
                """)
                .param("tenant", tenantId).param("agent", agentId).param("after", afterId).param("limit", limit)
                .query(JdbcRecallRepository::revocation).list();
    }

    @Override
    public void save(Notification n) {
        jdbc.sql("""
                INSERT INTO notification (notification_id, tenant_id, recall_id, recipient_id, recipient_type,
                    exposure_level, answer_ids, channel, address, status, sent_at, read_at, reminded_at)
                VALUES (:id, :tenant, :recall, :recipient, :recipientType, :level, :answers, :channel, :address,
                    :status, :sentAt, :readAt, :remindedAt)
                ON CONFLICT (notification_id) DO UPDATE SET status = EXCLUDED.status, sent_at = EXCLUDED.sent_at,
                    read_at = EXCLUDED.read_at, reminded_at = EXCLUDED.reminded_at
                """)
                .param("id", n.notificationId()).param("tenant", n.tenantId()).param("recall", n.recallId())
                .param("recipient", n.recipientId()).param("recipientType", n.recipientType())
                .param("level", n.level().name()).param("answers", n.answerIds().toArray(String[]::new))
                .param("channel", n.channel().name()).param("address", n.address())
                .param("status", n.status().name()).param("sentAt", ts(n.sentAt())).param("readAt", ts(n.readAt()))
                .param("remindedAt", ts(n.remindedAt()))
                .update();
    }

    @Override
    public boolean markCorrected(Notification n, String runId, List<String> answerIds, Instant at) {
        return jdbc.sql("""
                INSERT INTO notification_correction (notification_id, tenant_id, run_id, answer_ids, sent_at)
                VALUES (:id, :tenant, :run, :answers, :at)
                ON CONFLICT (notification_id) DO NOTHING
                """)
                .param("id", n.notificationId()).param("tenant", n.tenantId()).param("run", runId)
                .param("answers", answerIds.toArray(String[]::new)).param("at", ts(at))
                .update() == 1;
    }

    @Override
    public boolean saveApprovedRemediation(ApprovedRemediation approval, Instant at) {
        return jdbc.sql("""
                INSERT INTO remediation_approval (run_id, tenant_id, recall_id, answer_ids, approved_at)
                VALUES (:run, :tenant, :recall, :answers, :at)
                ON CONFLICT (run_id) DO NOTHING
                """)
                .param("run", approval.runId()).param("tenant", approval.tenantId())
                .param("recall", approval.recallId()).param("answers", approval.answerIds().toArray(String[]::new))
                .param("at", ts(at)).update() == 1;
    }

    @Override
    public List<ApprovedRemediation> remediationsToSend(int limit) {
        return jdbc.sql("""
                SELECT a.tenant_id, a.recall_id, a.run_id, a.answer_ids FROM remediation_approval a
                WHERE EXISTS (
                    SELECT 1 FROM notification n
                    WHERE n.recall_id = a.recall_id AND n.tenant_id = a.tenant_id
                      AND n.status IN ('QUEUED', 'SENT', 'READ') AND n.answer_ids && a.answer_ids
                      AND NOT EXISTS (SELECT 1 FROM notification_correction c
                                      WHERE c.notification_id = n.notification_id))
                ORDER BY a.approved_at, a.run_id
                LIMIT :limit
                """)
                .param("limit", limit)
                .query((rs, i) -> new ApprovedRemediation(rs.getString("tenant_id"), rs.getString("recall_id"),
                        rs.getString("run_id"), list(rs.getArray("answer_ids"))))
                .list();
    }

    @Override
    public Optional<Notification> findNotification(String notificationId) {
        return jdbc.sql("SELECT * FROM notification WHERE notification_id = :id").param("id", notificationId)
                .query(JdbcRecallRepository::notification).optional();
    }

    @Override
    public List<Notification> notifications(String recallId) {
        return jdbc.sql("SELECT * FROM notification WHERE recall_id = :recall ORDER BY notification_id")
                .param("recall", recallId).query(JdbcRecallRepository::notification).list();
    }

    private Recall recall(ResultSet rs, int row) throws SQLException {
        return new Recall(rs.getString("recall_id"), rs.getString("tenant_id"),
                RecallType.valueOf(rs.getString("recall_type")), Severity.valueOf(rs.getString("severity")),
                rs.getString("reason"), json.readValue(rs.getString("scope"), RecallScope.class),
                rs.getString("replacement_version_id"), rs.getString("opened_by"), instant(rs, "opened_at"),
                instant(rs, "awareness_at"), RecallStatus.valueOf(rs.getString("status")), rs.getString("impact_id"),
                rs.getString("impact_hash"), list(rs.getArray("space_ids")),
                json.readValue(rs.getString("approvals"), APPROVALS), rs.getString("notifications_approved_by"),
                rs.getString("closed_by"), rs.getString("close_reason"), instant(rs, "updated_at"));
    }

    private static Revocation revocation(ResultSet rs, int row) throws SQLException {
        int removed = rs.getInt("removed_count");
        return new Revocation(rs.getString("revocation_id"), rs.getString("tenant_id"), rs.getString("recall_id"),
                rs.getString("agent_id"), RecallType.valueOf(rs.getString("recall_type")),
                Severity.valueOf(rs.getString("severity")), rs.getString("document_id"),
                list(rs.getArray("version_ids")), list(rs.getArray("chunk_ids")),
                rs.getString("replacement_version_id"), instant(rs, "issued_at"), instant(rs, "ack_deadline"),
                RevocationStatus.valueOf(rs.getString("status")), instant(rs, "acked_at"),
                rs.wasNull() ? null : removed);
    }

    private static Notification notification(ResultSet rs, int row) throws SQLException {
        return new Notification(rs.getString("notification_id"), rs.getString("tenant_id"), rs.getString("recall_id"),
                rs.getString("recipient_id"), rs.getString("recipient_type"),
                ExposureLevel.valueOf(rs.getString("exposure_level")), list(rs.getArray("answer_ids")),
                NotificationChannel.valueOf(rs.getString("channel")), rs.getString("address"),
                NotificationStatus.valueOf(rs.getString("status")), instant(rs, "sent_at"), instant(rs, "read_at"),
                instant(rs, "reminded_at"));
    }

    private static List<String> list(Array array) throws SQLException {
        return Arrays.asList((String[]) array.getArray());
    }

    private static @Nullable Timestamp ts(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
