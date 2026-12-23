package com.recanta.contracts.events;

import com.recanta.contracts.model.NotificationKind;
import com.recanta.contracts.model.RecallType;
import com.recanta.contracts.model.Severity;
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
