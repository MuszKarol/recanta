package io.github.muszkarol.recanta.ingestion.pipeline;

import io.temporal.activity.ActivityInterface;
import java.time.Instant;

@ActivityInterface
public interface PipelineActivities {

    /** Records a stage the version reached; {@code current} is the furthest stage so far. */
    void record(PipelineStart start, StageReached event, Stage current);

    void stalled(PipelineStart start, Stage stage, Instant since);

    void finished(PipelineStart start, Stage stage);

    void abandoned(PipelineStart start, Stage stage, Instant since);
}
