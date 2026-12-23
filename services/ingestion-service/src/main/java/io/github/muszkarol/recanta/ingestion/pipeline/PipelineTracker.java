package io.github.muszkarol.recanta.ingestion.pipeline;

/** Tells a version's pipeline workflow that a stage was reached, starting the workflow if needed. */
public interface PipelineTracker {

    void reached(String tenantId, String documentId, String versionId, StageReached event);

    /** Used when Temporal is switched off: the pipeline still runs, only without the timeline and timeouts. */
    PipelineTracker NONE = (tenantId, documentId, versionId, event) -> { };
}
