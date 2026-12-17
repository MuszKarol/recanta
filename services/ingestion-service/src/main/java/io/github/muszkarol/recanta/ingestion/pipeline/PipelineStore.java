package io.github.muszkarol.recanta.ingestion.pipeline;

import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface PipelineStore {

    /** Adds a step and moves the run to {@code current}; a stalled run is running again. */
    void record(String tenantId, String documentId, String versionId, StageReached step, Stage current, Instant now);

    void markStalled(String versionId, Stage stage, Instant since, Instant now);

    void finish(String versionId, RunState state, Instant now);

    /** Remembers which review task decides a version, because review state events name only the task. */
    void linkReview(String tenantId, String documentId, String versionId, String reviewId, Instant now);

    Optional<String> versionOfReview(String reviewId);

    Optional<PipelineRun> find(String tenantId, String versionId);

    /** Newest first, only versions uploaded to one of {@code spaceIds}. */
    List<PipelineRun> list(String tenantId, @Nullable RunState state, Collection<String> spaceIds, int limit);
}
