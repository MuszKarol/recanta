package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.recall.application.port.in.Decision;
import io.github.muszkarol.recanta.recall.application.port.out.RecallWorkflows;
import io.github.muszkarol.recanta.recall.domain.Approval;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.time.Duration;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public class TemporalRecallWorkflows implements RecallWorkflows {

    private final WorkflowClient client;
    private final String taskQueue;
    private final Duration reminderAfter;

    public TemporalRecallWorkflows(WorkflowClient client, String taskQueue, Duration reminderAfter) {
        this.client = client;
        this.taskQueue = taskQueue;
        this.reminderAfter = reminderAfter;
    }

    @Override
    public void start(Recall recall) {
        RecallWorkflow workflow = client.newWorkflowStub(RecallWorkflow.class, WorkflowOptions.newBuilder()
                .setWorkflowId(recall.recallId())
                .setTaskQueue(taskQueue)
                .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
                .build());
        WorkflowClient.start(workflow::run, new RecallRequest(recall.recallId(), recall.type(), recall.severity(),
                recall.awarenessAt(), reminderAfter));
    }

    @Override
    public void approve(String recallId, Approval approval) {
        afterCommit(() -> stub(recallId).approve(approval));
    }

    @Override
    public void cancel(String recallId, String actorId, String reason) {
        afterCommit(() -> stub(recallId).cancel(new Decision(actorId, reason)));
    }

    @Override
    public void approveNotifications(String recallId, Approval approval) {
        afterCommit(() -> stub(recallId).approveNotifications(approval));
    }

    @Override
    public void revocationAcked(String recallId, String revocationId) {
        afterCommit(() -> stub(recallId).revocationAcked(revocationId));
    }

    @Override
    public void close(String recallId, String actorId, String reason) {
        afterCommit(() -> stub(recallId).close(new Decision(actorId, reason)));
    }

    /**
     * Signals go out once the caller's transaction commits, so the workflow never reads state older than the
     * decision it is told about. Starting stays inside the transaction: a failed start rolls the recall back.
     */
    private static void afterCommit(Runnable signal) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            signal.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                signal.run();
            }
        });
    }

    private RecallWorkflow stub(String recallId) {
        return client.newWorkflowStub(RecallWorkflow.class, recallId);
    }
}
