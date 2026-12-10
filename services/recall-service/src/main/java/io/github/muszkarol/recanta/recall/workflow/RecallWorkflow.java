package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.recall.application.port.in.Decision;
import io.github.muszkarol.recanta.recall.domain.Approval;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/** One workflow per recall, with the recall id as workflow id. Human decisions arrive as signals. */
@WorkflowInterface
public interface RecallWorkflow {

    @WorkflowMethod
    RecallOutcome run(RecallRequest request);

    @SignalMethod
    void approve(Approval approval);

    @SignalMethod
    void cancel(Decision decision);

    @SignalMethod
    void approveNotifications(Approval approval);

    @SignalMethod
    void revocationAcked(String revocationId);

    @SignalMethod
    void close(Decision decision);

    @QueryMethod
    RecallStatus status();
}
