package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.recall.application.RecallSteps.AssessResult;
import io.github.muszkarol.recanta.recall.application.RecallSteps.RevocationState;
import io.temporal.activity.ActivityInterface;
import java.time.Instant;

/** Every activity takes the workflow's time, so deadlines follow workflow timers, not the worker's clock. */
@ActivityInterface
public interface RecallActivities {

    AssessResult assess(String recallId, Instant now);

    void markApproved(String recallId, Instant now);

    boolean contain(String recallId, Instant now);

    int issueRevocations(String recallId, Instant now);

    int prepareNotifications(String recallId, Instant now);

    int sendNotifications(String recallId, Instant now);

    void startMonitoring(String recallId, Instant now);

    RevocationState revocationState(String recallId, Instant now);

    int markOverdue(String recallId, Instant now);

    int remindUnread(String recallId, Instant now);

    void breachReminder(String recallId, long hoursLeft, Instant now);

    void closeRecall(String recallId, String actorId, String reason, Instant now);

    void cancelRecall(String recallId, String actorId, String reason, Instant now);
}
