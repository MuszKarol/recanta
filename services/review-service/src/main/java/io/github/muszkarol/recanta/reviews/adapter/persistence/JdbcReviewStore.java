package io.github.muszkarol.recanta.reviews.adapter.persistence;

import io.github.muszkarol.recanta.reviews.application.port.out.ReviewRepository;
import io.github.muszkarol.recanta.reviews.domain.DecisionState;
import io.github.muszkarol.recanta.reviews.domain.ReviewDecision;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewKind;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import io.github.muszkarol.recanta.reviews.domain.ReviewerRole;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcReviewStore implements ReviewRepository {

    private static final TypeReference<List<ReviewerRole>> ROLES = new TypeReference<>() {};
    private static final TypeReference<Map<String, String>> DETAILS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcReviewStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void save(ReviewItem i) {
        jdbc.sql("""
                INSERT INTO review_item (review_id, tenant_id, kind, subject_id, title, space_ids, submitted_by,
                    required_approvals, eligible_reviewers, details, status, approved_by, rejected_by, requested_at,
                    due_at, overdue_at, updated_at)
                VALUES (:id, :tenant, :kind, :subject, :title, :spaces, :submittedBy, :required,
                    CAST(:roles AS JSONB), CAST(:details AS JSONB), :status, :approvedBy, :rejectedBy, :requestedAt,
                    :dueAt, :overdueAt, :updatedAt)
                ON CONFLICT (review_id) DO UPDATE SET title = EXCLUDED.title, space_ids = EXCLUDED.space_ids,
                    submitted_by = EXCLUDED.submitted_by, required_approvals = EXCLUDED.required_approvals,
                    eligible_reviewers = EXCLUDED.eligible_reviewers, details = EXCLUDED.details,
                    status = EXCLUDED.status, approved_by = EXCLUDED.approved_by, rejected_by = EXCLUDED.rejected_by,
                    requested_at = EXCLUDED.requested_at, due_at = EXCLUDED.due_at,
                    overdue_at = EXCLUDED.overdue_at, updated_at = EXCLUDED.updated_at
                """)
                .param("id", i.id()).param("tenant", i.tenantId()).param("kind", i.kind().name())
                .param("subject", i.subjectId()).param("title", i.title())
                .param("spaces", i.spaceIds().toArray(String[]::new)).param("submittedBy", i.submittedBy())
                .param("required", i.requiredApprovals())
                .param("roles", json.writeValueAsString(i.eligibleReviewers()))
                .param("details", json.writeValueAsString(i.details())).param("status", i.status().name())
                .param("approvedBy", i.approvedBy().toArray(String[]::new)).param("rejectedBy", i.rejectedBy())
                .param("requestedAt", Timestamp.from(i.requestedAt())).param("dueAt", timestamp(i.dueAt()))
                .param("overdueAt", timestamp(i.overdueAt())).param("updatedAt", Timestamp.from(i.updatedAt()))
                .update();
        jdbc.sql("DELETE FROM review_decision WHERE review_id = :id").param("id", i.id()).update();
        for (int seq = 0; seq < i.decisions().size(); seq++) {
            ReviewDecision d = i.decisions().get(seq);
            jdbc.sql("""
                    INSERT INTO review_decision (review_id, seq, reviewer_id, approve, comment, classification, state,
                        refused_reason, decided_at)
                    VALUES (:id, :seq, :reviewer, :approve, :comment, :classification, :state, :refusedReason,
                        :decidedAt)
                    """)
                    .param("id", i.id()).param("seq", seq).param("reviewer", d.reviewerId())
                    .param("approve", d.approve()).param("comment", d.comment())
                    .param("classification", d.classification()).param("state", d.state().name())
                    .param("refusedReason", d.refusedReason()).param("decidedAt", Timestamp.from(d.decidedAt()))
                    .update();
        }
    }

    @Override
    public Optional<ReviewItem> find(String tenantId, String reviewId) {
        return one("SELECT * FROM review_item WHERE tenant_id = :tenant AND review_id = :id", tenantId, reviewId);
    }

    @Override
    public Optional<ReviewItem> lock(String tenantId, String reviewId) {
        return one("SELECT * FROM review_item WHERE tenant_id = :tenant AND review_id = :id FOR UPDATE", tenantId,
                reviewId);
    }

    @Override
    public Optional<ReviewItem> lockBySubject(String tenantId, ReviewKind kind, String subjectId) {
        return jdbc.sql("""
                SELECT * FROM review_item WHERE tenant_id = :tenant AND kind = :kind AND subject_id = :subject
                FOR UPDATE
                """)
                .param("tenant", tenantId).param("kind", kind.name()).param("subject", subjectId)
                .query(this::item).optional().map(this::withDecisions);
    }

    @Override
    public List<ReviewItem> list(String tenantId, @Nullable ReviewStatus status, int limit) {
        return jdbc.sql("""
                SELECT * FROM review_item WHERE tenant_id = :tenant AND (CAST(:status AS VARCHAR) IS NULL
                    OR status = :status) ORDER BY requested_at DESC, review_id DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("status", status == null ? null : status.name())
                .param("limit", limit).query(this::item).list().stream().map(this::withDecisions).toList();
    }

    @Override
    public List<ReviewItem> newlyOverdue(Instant now, int limit) {
        return jdbc.sql("""
                SELECT * FROM review_item WHERE status = 'OPEN' AND overdue_at IS NULL AND due_at <= :now
                ORDER BY due_at LIMIT :limit FOR UPDATE SKIP LOCKED
                """)
                .param("now", Timestamp.from(now)).param("limit", limit).query(this::item).list().stream()
                .map(this::withDecisions).toList();
    }

    private Optional<ReviewItem> one(String sql, String tenantId, String reviewId) {
        return jdbc.sql(sql).param("tenant", tenantId).param("id", reviewId).query(this::item).optional()
                .map(this::withDecisions);
    }

    private ReviewItem withDecisions(ReviewItem i) {
        List<ReviewDecision> decisions = jdbc.sql("SELECT * FROM review_decision WHERE review_id = :id ORDER BY seq")
                .param("id", i.id()).query(JdbcReviewStore::decision).list();
        return new ReviewItem(i.id(), i.tenantId(), i.kind(), i.subjectId(), i.title(), i.spaceIds(),
                i.submittedBy(), i.requiredApprovals(), i.eligibleReviewers(), i.details(), i.status(),
                i.approvedBy(), i.rejectedBy(), decisions, i.requestedAt(), i.dueAt(), i.overdueAt(), i.updatedAt());
    }

    private ReviewItem item(ResultSet rs, int row) throws SQLException {
        return new ReviewItem(rs.getString("review_id"), rs.getString("tenant_id"),
                ReviewKind.valueOf(rs.getString("kind")), rs.getString("subject_id"), rs.getString("title"),
                Arrays.asList((String[]) rs.getArray("space_ids").getArray()), rs.getString("submitted_by"),
                rs.getInt("required_approvals"), json.readValue(rs.getString("eligible_reviewers"), ROLES),
                json.readValue(rs.getString("details"), DETAILS), ReviewStatus.valueOf(rs.getString("status")),
                Arrays.asList((String[]) rs.getArray("approved_by").getArray()), rs.getString("rejected_by"),
                List.of(), rs.getTimestamp("requested_at").toInstant(), instant(rs, "due_at"),
                instant(rs, "overdue_at"), rs.getTimestamp("updated_at").toInstant());
    }

    private static ReviewDecision decision(ResultSet rs, int row) throws SQLException {
        int level = rs.getInt("classification");
        Integer classification = rs.wasNull() ? null : level;
        return new ReviewDecision(rs.getString("reviewer_id"), rs.getBoolean("approve"), rs.getString("comment"),
                classification, DecisionState.valueOf(rs.getString("state")),
                rs.getString("refused_reason"), rs.getTimestamp("decided_at").toInstant());
    }

    private static @Nullable Timestamp timestamp(@Nullable Instant at) {
        return at == null ? null : Timestamp.from(at);
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}
