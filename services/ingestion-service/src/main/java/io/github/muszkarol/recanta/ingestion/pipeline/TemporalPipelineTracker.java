package io.github.muszkarol.recanta.ingestion.pipeline;

import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TemporalPipelineTracker implements PipelineTracker {

    private static final Logger log = LoggerFactory.getLogger(TemporalPipelineTracker.class);

    private final WorkflowClient client;
    private final String taskQueue;
    private final PipelineProperties props;

    public TemporalPipelineTracker(WorkflowClient client, String taskQueue, PipelineProperties props) {
        this.client = client;
        this.taskQueue = taskQueue;
        this.props = props;
    }

    public static String workflowId(String versionId) {
        return "pipeline-" + versionId;
    }

    @Override
    public void reached(String tenantId, String documentId, String versionId, StageReached event) {
        PipelineWorkflow workflow = client.newWorkflowStub(PipelineWorkflow.class, WorkflowOptions.newBuilder()
                .setWorkflowId(workflowId(versionId))
                .setTaskQueue(taskQueue)
                .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
                .setWorkflowExecutionTimeout(props.abandonAfter().plus(Duration.ofDays(1)))
                .build());
        var start = new PipelineStart(tenantId, documentId, versionId, props.stageTimeout(), props.reviewTimeout(),
                props.abandonAfter());
        var request = client.newSignalWithStartRequest();
        request.add(workflow::run, start);
        request.add(workflow::reached, event);
        try {
            client.signalWithStart(request);
        } catch (WorkflowExecutionAlreadyStarted e) {
            log.debug("Pipeline of {} already finished; {} ignored", versionId, event.stage());
        }
    }
}
