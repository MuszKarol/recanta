package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import java.time.Instant;

/** Every channel failed after the retries; the recall report lists the person as not reached. */
public record NotificationFailed(
        String tenantId,
        String notificationId,
        String recallId,
        String recipientId,
        NotificationKind kind,
        int attempts,
        String lastError,
        Instant failedAt) {}
