package io.github.muszkarol.recanta.ingestion.pipeline;

import java.time.Duration;

/**
 * Input of one version's pipeline workflow. The timeouts are fixed when the workflow starts, so a configuration change
 * never alters the history of a running workflow.
 *
 * @param stageTimeout how long an automated step may take before the version counts as stalled
 * @param reviewTimeout how long a version may wait for a review decision before it counts as stalled
 * @param abandonAfter how long without progress before the workflow gives up on the version
 */
public record PipelineStart(String tenantId, String documentId, String versionId, Duration stageTimeout,
        Duration reviewTimeout, Duration abandonAfter) {}
