package io.github.muszkarol.recanta.ingestion.pipeline;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Follows one document version through the pipeline. The services stay choreographed over Kafka; each stage event
 * becomes a signal, and the workflow keeps the timeline, notices steps that stall and waits for the review decision.
 */
@WorkflowInterface
public interface PipelineWorkflow {

    @WorkflowMethod
    void run(PipelineStart start);

    @SignalMethod
    void reached(StageReached event);

    @QueryMethod
    Stage current();
}
