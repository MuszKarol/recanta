package io.github.muszkarol.recanta.notifications.domain;

import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** One message to one person about a recall: the first notification or its reminder. */
public record Dispatch(
        String dispatchId,
        String tenantId,
        String notificationId,
        String recallId,
        String recipientId,
        NotificationKind kind,
        RecallType recallType,
        Severity severity,
        Map<String, String> values,
        DispatchStatus status,
        @Nullable NotificationChannel channel,
        int attempts,
        Instant nextAttemptAt,
        @Nullable String lastError,
        Instant createdAt,
        @Nullable Instant completedAt) {

    private static final int MAX_ERROR = 500;

    public Dispatch {
        values = Map.copyOf(values);
    }

    public Dispatch sent(NotificationChannel via, Instant now) {
        return next(DispatchStatus.SENT, via, attempts + 1, nextAttemptAt, null, now);
    }

    public Dispatch skipped(Instant now) {
        return next(DispatchStatus.SKIPPED, null, attempts, nextAttemptAt, null, now);
    }

    /** Schedules the next attempt, or fails when the policy is exhausted. */
    public Dispatch attemptFailed(String error, RetryPolicy retry, Instant now) {
        int made = attempts + 1;
        return made >= retry.maxAttempts() ? failed(error, now)
                : next(DispatchStatus.PENDING, null, made, now.plus(retry.delayAfter(made)), error, null);
    }

    /** No retry can help, for example when the person has no address at all. */
    public Dispatch failed(String error, Instant now) {
        return next(DispatchStatus.FAILED, null, attempts + 1, nextAttemptAt, error, now);
    }

    private Dispatch next(DispatchStatus s, @Nullable NotificationChannel via, int made, Instant nextAt,
            @Nullable String error, @Nullable Instant completed) {
        String trimmed = error == null || error.length() <= MAX_ERROR ? error : error.substring(0, MAX_ERROR);
        return new Dispatch(dispatchId, tenantId, notificationId, recallId, recipientId, kind, recallType, severity,
                values, s, via, made, nextAt, trimmed, createdAt, completed);
    }
}
