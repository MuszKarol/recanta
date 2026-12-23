package com.recanta.contracts.events;

import com.recanta.contracts.model.NotificationChannel;
import com.recanta.contracts.model.NotificationKind;
import java.time.Instant;

public record NotificationSent(
        String tenantId,
        String notificationId,
        String recallId,
        String recipientId,
        NotificationKind kind,
        NotificationChannel channel,
        Instant sentAt) {}
