package io.github.muszkarol.recanta.ingestion.pipeline;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public class PipelineWorkflowImpl implements PipelineWorkflow {

    private final PipelineActivities activities = Workflow.newActivityStub(PipelineActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(30))
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setInitialInterval(Duration.ofSeconds(1))
                            .setMaximumInterval(Duration.ofMinutes(5))
                            .build())
                    .build());

    private final Deque<StageReached> inbox = new ArrayDeque<>();
    private final Set<Stage> seen = EnumSet.noneOf(Stage.class);
    private @Nullable Stage current;

    @Override
    public void run(PipelineStart start) {
        Instant lastProgress = now();
        boolean stallReported = false;
        while (true) {
            if (drain(start)) {
                lastProgress = now();
                stallReported = false;
            }
            if (current != null && current.terminal()) {
                activities.finished(start, current);
                return;
            }
            Duration allowed = current != null && current.human() ? start.reviewTimeout() : start.stageTimeout();
            Instant deadline = stallReported ? lastProgress.plus(start.abandonAfter()) : lastProgress.plus(allowed);
            Duration wait = Duration.between(now(), deadline);
            boolean signalled = wait.isPositive() ? Workflow.await(wait, () -> !inbox.isEmpty()) : !inbox.isEmpty();
            if (signalled) {
                continue;
            }
            Stage at = current == null ? Stage.UPLOADED : current;
            if (!stallReported) {
                activities.stalled(start, at, lastProgress);
                stallReported = true;
            } else {
                activities.abandoned(start, at, lastProgress);
                return;
            }
        }
    }

    /** Applies queued events; returns whether the version moved on. Older or repeated stages only fill the timeline. */
    private boolean drain(PipelineStart start) {
        boolean progressed = false;
        while (!inbox.isEmpty()) {
            StageReached event = inbox.poll();
            if (!seen.add(event.stage())) {
                continue;
            }
            if (current == null || event.stage().terminal() || event.stage().ordinal() > current.ordinal()) {
                if (current == null || !current.terminal()) {
                    current = event.stage();
                    progressed = true;
                }
            }
            activities.record(start, event, current);
        }
        return progressed;
    }

    @Override
    public void reached(StageReached event) {
        inbox.add(event);
    }

    @Override
    public Stage current() {
        return current == null ? Stage.UPLOADED : current;
    }

    private static Instant now() {
        return Instant.ofEpochMilli(Workflow.currentTimeMillis());
    }
}
