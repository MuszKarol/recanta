package io.github.muszkarol.recanta.steward.proposal;

import io.github.muszkarol.recanta.steward.classify.Reason;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcChangeReviews implements ChangeReviews {

    private final JdbcClient jdbc;

    JdbcChangeReviews(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ChangeReview> find(String tenantId, String versionId) {
        return jdbc.sql("SELECT * FROM change_review WHERE tenant_id = ? AND version_id = ?")
                .params(tenantId, versionId)
                .query(JdbcChangeReviews::map)
                .optional();
    }

    @Override
    public void save(ChangeReview r) {
        jdbc.sql("""
                INSERT INTO change_review (tenant_id, version_id, previous_version_id, document_id, changes, reasons,
                    justification, outcome, recall_id, impact_id, reviewed_at, decided_at)
                VALUES (?, ?, ?, ?, ?, string_to_array(?, ','), ?, ?, ?, ?, ?, ?)
                ON CONFLICT (tenant_id, version_id) DO NOTHING
                """)
                .params(r.tenantId(), r.versionId(), r.previousVersionId(), r.documentId(), r.changes(),
                        r.reasons().stream().map(Enum::name).sorted().collect(Collectors.joining(",")),
                        r.justification(), r.outcome().name(), r.recallId(), r.impactId(),
                        Timestamp.from(r.reviewedAt()), r.decidedAt() == null ? null : Timestamp.from(r.decidedAt()))
                .update();
    }

    @Override
    public boolean decide(String tenantId, String recallId, Outcome outcome, Instant at) {
        return jdbc.sql("""
                UPDATE change_review SET outcome = ?, decided_at = ?
                WHERE tenant_id = ? AND recall_id = ? AND outcome = 'PROPOSED'
                """)
                .params(outcome.name(), Timestamp.from(at), tenantId, recallId)
                .update() == 1;
    }

    @Override
    public List<ChangeReview> recent(String tenantId, int limit) {
        return jdbc.sql("SELECT * FROM change_review WHERE tenant_id = ? ORDER BY reviewed_at DESC, version_id LIMIT ?")
                .params(tenantId, limit)
                .query(JdbcChangeReviews::map)
                .list();
    }

    @Override
    public Map<Outcome, Long> countByOutcome(String tenantId) {
        Map<Outcome, Long> counts = new EnumMap<>(Outcome.class);
        jdbc.sql("SELECT outcome, count(*) AS n FROM change_review WHERE tenant_id = ? GROUP BY outcome")
                .param(tenantId)
                .query((rs, row) -> counts.put(Outcome.valueOf(rs.getString("outcome")), rs.getLong("n")))
                .list();
        return counts;
    }

    private static ChangeReview map(ResultSet rs, int row) throws SQLException {
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        Arrays.stream((String[]) rs.getArray("reasons").getArray()).map(Reason::valueOf).forEach(reasons::add);
        Timestamp decided = rs.getTimestamp("decided_at");
        return new ChangeReview(rs.getString("tenant_id"), rs.getString("version_id"),
                rs.getString("previous_version_id"), rs.getString("document_id"), rs.getInt("changes"), reasons,
                rs.getString("justification"), Outcome.valueOf(rs.getString("outcome")), rs.getString("recall_id"),
                rs.getString("impact_id"), rs.getTimestamp("reviewed_at").toInstant(),
                decided == null ? null : decided.toInstant());
    }
}
