package io.github.muszkarol.recanta.ingestion.pipeline;

import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcPipelineStore implements PipelineStore {

    private final JdbcClient jdbc;

    JdbcPipelineStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void record(String tenantId, String documentId, String versionId, StageReached step, Stage current,
            Instant now) {
        jdbc.sql("""
                INSERT INTO pipeline_run (version_id, tenant_id, document_id, state, stage, started_at, updated_at)
                VALUES (:version, :tenant, :doc, 'RUNNING', :current, :at, :now)
                ON CONFLICT (version_id) DO UPDATE SET
                    state = CASE WHEN pipeline_run.stage <> EXCLUDED.stage AND pipeline_run.state = 'STALLED'
                        THEN 'RUNNING' ELSE pipeline_run.state END,
                    stalled_since = CASE WHEN pipeline_run.stage <> EXCLUDED.stage THEN NULL
                        ELSE pipeline_run.stalled_since END,
                    stage = EXCLUDED.stage,
                    started_at = LEAST(pipeline_run.started_at, EXCLUDED.started_at),
                    updated_at = EXCLUDED.updated_at
                """)
                .param("version", versionId).param("tenant", tenantId).param("doc", documentId)
                .param("current", current.name()).param("at", Timestamp.from(step.at()))
                .param("now", Timestamp.from(now))
                .update();
        jdbc.sql("""
                INSERT INTO pipeline_step (version_id, tenant_id, stage, reached_at, detail)
                VALUES (:version, :tenant, :stage, :at, :detail) ON CONFLICT DO NOTHING
                """)
                .param("version", versionId).param("tenant", tenantId).param("stage", step.stage().name())
                .param("at", Timestamp.from(step.at())).param("detail", step.detail())
                .update();
    }

    @Override
    public void markStalled(String versionId, Stage stage, Instant since, Instant now) {
        jdbc.sql("""
                UPDATE pipeline_run SET state = 'STALLED', stalled_since = :since, updated_at = :now
                WHERE version_id = :version AND state IN ('RUNNING', 'STALLED')
                """)
                .param("since", Timestamp.from(since)).param("now", Timestamp.from(now)).param("version", versionId)
                .update();
    }

    @Override
    public void finish(String versionId, RunState state, Instant now) {
        jdbc.sql("""
                UPDATE pipeline_run SET state = :state, finished_at = :now, updated_at = :now, stalled_since = NULL
                WHERE version_id = :version
                """)
                .param("state", state.name()).param("now", Timestamp.from(now)).param("version", versionId)
                .update();
    }

    @Override
    public void linkReview(String tenantId, String documentId, String versionId, String reviewId, Instant now) {
        jdbc.sql("""
                INSERT INTO pipeline_run (version_id, tenant_id, document_id, state, stage, review_id, started_at,
                    updated_at)
                VALUES (:version, :tenant, :doc, 'RUNNING', 'IN_REVIEW', :review, :now, :now)
                ON CONFLICT (version_id) DO UPDATE SET review_id = EXCLUDED.review_id
                """)
                .param("version", versionId).param("tenant", tenantId).param("doc", documentId)
                .param("review", reviewId).param("now", Timestamp.from(now))
                .update();
    }

    @Override
    public Optional<String> versionOfReview(String reviewId) {
        return jdbc.sql("SELECT version_id FROM pipeline_run WHERE review_id = :review")
                .param("review", reviewId).query(String.class).optional();
    }

    @Override
    public Optional<PipelineRun> find(String tenantId, String versionId) {
        return jdbc.sql("SELECT * FROM pipeline_run WHERE tenant_id = :tenant AND version_id = :version")
                .param("tenant", tenantId).param("version", versionId)
                .query((rs, row) -> run(rs, steps(versionId))).optional();
    }

    @Override
    public List<ListedRun> list(String tenantId, @Nullable RunState state, Collection<String> spaceIds,
            int limit) {
        if (spaceIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT p.*, u.title, u.number FROM pipeline_run p
                JOIN upload u ON u.version_id = p.version_id AND u.tenant_id = p.tenant_id
                WHERE p.tenant_id = :tenant AND u.space_id IN (:spaces)
                    AND (CAST(:state AS VARCHAR) IS NULL OR p.state = :state)
                ORDER BY p.updated_at DESC LIMIT :limit
                """)
                .param("tenant", tenantId).param("state", state == null ? null : state.name())
                .param("spaces", List.copyOf(spaceIds)).param("limit", limit)
                .query((rs, row) -> new ListedRun(run(rs, List.of()), rs.getString("title"), rs.getInt("number")))
                .list();
    }

    private List<StageReached> steps(String versionId) {
        return jdbc.sql("SELECT * FROM pipeline_step WHERE version_id = :version ORDER BY reached_at, stage")
                .param("version", versionId)
                .query((rs, row) -> new StageReached(Stage.valueOf(rs.getString("stage")),
                        rs.getTimestamp("reached_at").toInstant(), rs.getString("detail")))
                .list();
    }

    private static PipelineRun run(ResultSet rs, List<StageReached> steps) throws SQLException {
        return new PipelineRun(rs.getString("version_id"), rs.getString("tenant_id"), rs.getString("document_id"),
                RunState.valueOf(rs.getString("state")), Stage.valueOf(rs.getString("stage")),
                rs.getString("review_id"), rs.getTimestamp("started_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(), instant(rs.getTimestamp("stalled_since")),
                instant(rs.getTimestamp("finished_at")), steps);
    }

    private static @Nullable Instant instant(@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
