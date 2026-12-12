package io.github.muszkarol.recanta.ingestion.pipeline;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The read model of one version's pipeline, written by the workflow's activities. */
public record PipelineRun(
        String versionId,
        String tenantId,
        String documentId,
        RunState state,
        Stage stage,
        @Nullable String reviewId,
        Instant startedAt,
        Instant updatedAt,
        @Nullable Instant stalledSince,
        @Nullable Instant finishedAt,
        List<StageReached> steps) {

    /** RUNNING and STALLED are open; the rest are final. */
    public enum RunState { RUNNING, STALLED, PUBLISHED, REJECTED, FAILED, ABANDONED }

    public PipelineRun {
        steps = List.copyOf(steps);
    }
}
