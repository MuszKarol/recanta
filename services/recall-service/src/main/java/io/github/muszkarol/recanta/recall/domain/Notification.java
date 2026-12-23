package io.github.muszkarol.recanta.recall.domain;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record Notification(
        String notificationId,
        String tenantId,
        String recallId,
        String recipientId,
        String recipientType,
        ExposureLevel level,
        List<String> answerIds,
        NotificationChannel channel,
        @Nullable String address,
        NotificationStatus status,
        @Nullable Instant sentAt,
        @Nullable Instant readAt,
        @Nullable Instant remindedAt) {

    public Notification {
        answerIds = List.copyOf(answerIds);
    }

    public Notification with(NotificationStatus next, @Nullable Instant sent, @Nullable Instant read,
            @Nullable Instant reminded) {
        return new Notification(notificationId, tenantId, recallId, recipientId, recipientType, level, answerIds,
                channel, address, next, sent, read, reminded);
    }

    public Notification via(NotificationChannel used) {
        return new Notification(notificationId, tenantId, recallId, recipientId, recipientType, level, answerIds,
                used, address, status, sentAt, readAt, remindedAt);
    }
}
