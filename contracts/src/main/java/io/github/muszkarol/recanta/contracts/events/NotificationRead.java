package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

/** The recipient confirmed reading through the signed link; reminders stop. */
public record NotificationRead(
        String tenantId,
        String notificationId,
        String recallId,
        String recipientId,
        Instant readAt) {}
