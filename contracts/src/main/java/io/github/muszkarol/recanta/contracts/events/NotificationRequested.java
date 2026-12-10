package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.Map;

/**
 * recall-service asks notification-service to reach a person about a recall, after the steward approved sending.
 *
 * @param values template values (reason, answers, replacement, openedAt); the template itself is chosen by the
 *               notification service
 */
public record NotificationRequested(
        String tenantId,
        String notificationId,
        String recallId,
        String recipientId,
        NotificationKind kind,
        RecallType recallType,
        Severity severity,
        Map<String, String> values,
        Instant requestedAt) {

    public NotificationRequested {
        values = Map.copyOf(values);
    }
}
