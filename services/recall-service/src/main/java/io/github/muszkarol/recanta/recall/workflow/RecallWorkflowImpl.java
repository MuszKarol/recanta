package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.recall.application.RecallSteps.AssessResult;
import io.github.muszkarol.recanta.recall.application.RecallSteps.RevocationState;
import io.github.muszkarol.recanta.recall.application.port.in.Decision;
import io.github.muszkarol.recanta.recall.domain.Approval;
import io.github.muszkarol.recanta.recall.domain.ApprovalPolicy;
import io.github.muszkarol.recanta.recall.domain.RecallPlan;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Async;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Recall lifecycle. Nothing changes before approval: the dry run only computes reach. For a LEAK with personal
 * data the GDPR clock runs from the moment of awareness, in parallel with containment, and keeps reminding the
 * DPO until 72 hours have passed even if the recall closes earlier.
 */
public class RecallWorkflowImpl implements RecallWorkflow {

    static final long[] BREACH_REMINDERS_HOURS = {24, 48, 66, 72};
    static final long BREACH_HOURS = 72;

    private final RecallActivities steps = Workflow.newActivityStub(RecallActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofMinutes(5))
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setInitialInterval(Duration.ofSeconds(2))
                            .setBackoffCoefficient(2)
                            .setMaximumInterval(Duration.ofMinutes(10))
                            .build())
                    .build());

    private RecallStatus status = RecallStatus.OPENED;
    private final List<Approval> approvals = new ArrayList<>();
    private @Nullable Decision cancelled;
    private @Nullable Decision closeRequest;
    private boolean notificationsApproved;
    private int ackSignals;

    @Override
    public RecallOutcome run(RecallRequest request) {
        String id = request.recallId();
        RecallPlan plan = RecallPlan.of(request.type());

        AssessResult assessed = steps.assess(id, now());
        status = RecallStatus.ASSESSED;
        Promise<Void> breachClock = plan.breachClock() && assessed.personalData()
                ? Async.procedure(this::breachClock, id, request.awarenessAt()) : null;

        Workflow.await(() -> cancelled != null || ApprovalPolicy.satisfied(request.severity(), approvals));
        if (cancelled != null) {
            steps.cancelRecall(id, cancelled.actorId(), cancelled.reason(), now());
            status = RecallStatus.CANCELLED;
            return new RecallOutcome(id, status, 0, 0);
        }

        steps.markApproved(id, now());
        status = RecallStatus.APPROVED;
        if (steps.contain(id, now())) {
            status = RecallStatus.CONTAINED;
        }
        int issued = steps.issueRevocations(id, now());
        int drafted = steps.prepareNotifications(id, now());
        status = RecallStatus.NOTIFYING;

        int sent = 0;
        Instant reminderDue = null;
        if (drafted > 0) {
            Workflow.await(() -> notificationsApproved || closeRequest != null);
            if (notificationsApproved) {
                sent = steps.sendNotifications(id, now());
                reminderDue = sent > 0 ? now().plus(request.reminderAfter()) : null;
            }
        }

        steps.startMonitoring(id, now());
        status = RecallStatus.MONITORING;
        boolean reminded = reminderDue == null;
        while (closeRequest == null) {
            RevocationState state = steps.revocationState(id, now());
            if (state.overdueNow() > 0) {
                steps.markOverdue(id, now());
                continue;
            }
            if (!reminded && !now().isBefore(reminderDue)) {
                steps.remindUnread(id, now());
                reminded = true;
                continue;
            }
            if (state.pending() == 0 && reminded) {
                break;
            }
            Instant wake = earliest(state.nextDeadline(), reminded ? null : reminderDue);
            int seen = ackSignals;
            if (wake == null) {
                Workflow.await(() -> ackSignals != seen || closeRequest != null);
            } else {
                Workflow.await(Duration.between(now(), wake), () -> ackSignals != seen || closeRequest != null);
            }
        }

        Decision close = closeRequest != null ? closeRequest
                : new Decision("recall-workflow", "All revocations acknowledged");
        steps.closeRecall(id, close.actorId(), close.reason(), now());
        status = RecallStatus.CLOSED;
        if (breachClock != null) {
            breachClock.get();
        }
        return new RecallOutcome(id, status, issued, sent);
    }

    private void breachClock(String recallId, Instant awarenessAt) {
        for (long hours : BREACH_REMINDERS_HOURS) {
            Duration wait = Duration.between(now(), awarenessAt.plus(Duration.ofHours(hours)));
            if (wait.isNegative()) {
                continue;
            }
            Workflow.sleep(wait);
            if (status == RecallStatus.CANCELLED) {
                return;
            }
            steps.breachReminder(recallId, BREACH_HOURS - hours, now());
        }
    }

    @Override
    public void approve(Approval approval) {
        if (approvals.stream().noneMatch(a -> a.actorId().equals(approval.actorId()))) {
            approvals.add(approval);
        }
    }

    @Override
    public void cancel(Decision decision) {
        if (status == RecallStatus.OPENED || status == RecallStatus.ASSESSED) {
            cancelled = decision;
        }
    }

    @Override
    public void approveNotifications(Approval approval) {
        notificationsApproved = true;
    }

    @Override
    public void revocationAcked(String revocationId) {
        ackSignals++;
    }

    @Override
    public void close(Decision decision) {
        if (status == RecallStatus.NOTIFYING || status == RecallStatus.MONITORING) {
            closeRequest = decision;
        }
    }

    @Override
    public RecallStatus status() {
        return status;
    }

    private static Instant now() {
        return Instant.ofEpochMilli(Workflow.currentTimeMillis());
    }

    private static @Nullable Instant earliest(@Nullable Instant a, @Nullable Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isBefore(b) ? a : b;
    }
}
