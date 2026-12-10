package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.recall.application.RecallSteps;
import io.github.muszkarol.recanta.recall.application.RecallSteps.AssessResult;
import io.github.muszkarol.recanta.recall.application.RecallSteps.RevocationState;
import java.time.Instant;
import org.springframework.transaction.support.TransactionOperations;

/** Runs each step in its own transaction, so the outbox event and the state change commit together. */
public class RecallActivitiesImpl implements RecallActivities {

    private final RecallSteps steps;
    private final TransactionOperations tx;

    public RecallActivitiesImpl(RecallSteps steps, TransactionOperations tx) {
        this.steps = steps;
        this.tx = tx;
    }

    @Override
    public AssessResult assess(String recallId, Instant now) {
        return tx.execute(s -> steps.assess(recallId, now));
    }

    @Override
    public void markApproved(String recallId, Instant now) {
        tx.executeWithoutResult(s -> steps.approved(recallId, now));
    }

    @Override
    public boolean contain(String recallId, Instant now) {
        return Boolean.TRUE.equals(tx.execute(s -> steps.contain(recallId, now)));
    }

    @Override
    public int issueRevocations(String recallId, Instant now) {
        return count(tx.execute(s -> steps.issueRevocations(recallId, now)));
    }

    @Override
    public int prepareNotifications(String recallId, Instant now) {
        return count(tx.execute(s -> steps.prepareNotifications(recallId, now)));
    }

    @Override
    public int sendNotifications(String recallId, Instant now) {
        return count(tx.execute(s -> steps.sendNotifications(recallId, now)));
    }

    @Override
    public void startMonitoring(String recallId, Instant now) {
        tx.executeWithoutResult(s -> steps.monitoring(recallId, now));
    }

    @Override
    public RevocationState revocationState(String recallId, Instant now) {
        return steps.revocationState(recallId, now);
    }

    @Override
    public int markOverdue(String recallId, Instant now) {
        return count(tx.execute(s -> steps.markOverdue(recallId, now)));
    }

    @Override
    public int remindUnread(String recallId, Instant now) {
        return count(tx.execute(s -> steps.remindUnread(recallId, now)));
    }

    @Override
    public void breachReminder(String recallId, long hoursLeft, Instant now) {
        tx.executeWithoutResult(s -> steps.breachReminder(recallId, hoursLeft, now));
    }

    @Override
    public void closeRecall(String recallId, String actorId, String reason, Instant now) {
        tx.executeWithoutResult(s -> steps.close(recallId, actorId, reason, now));
    }

    @Override
    public void cancelRecall(String recallId, String actorId, String reason, Instant now) {
        tx.executeWithoutResult(s -> steps.cancel(recallId, actorId, reason, now));
    }

    private static int count(Integer value) {
        return value == null ? 0 : value;
    }
}
