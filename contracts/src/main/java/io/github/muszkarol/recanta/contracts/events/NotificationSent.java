package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import java.time.Instant;

public record NotificationSent(
        String tenantId,
        String notificationId,
        String recallId,
        String recipientId,
        NotificationKind kind,
        NotificationChannel channel,
        Instant sentAt) {}
