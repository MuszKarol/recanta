package com.recanta.recall.application;

import com.recanta.commons.audit.AuditClient;
import com.recanta.commons.audit.AuditEvent;
import com.recanta.contracts.events.NotificationFailed;
import com.recanta.contracts.events.NotificationRead;
import com.recanta.contracts.events.NotificationSent;
import com.recanta.contracts.model.NotificationKind;
import com.recanta.recall.application.port.out.RecallRepository;
import com.recanta.recall.domain.Notification;
import com.recanta.recall.domain.NotificationChannel;
import com.recanta.recall.domain.NotificationStatus;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/** Applies what notification-service reports, so the recall report and reminders see the real state. */
@Transactional
public class NotificationOutcomes {

    private final RecallRepository recalls;
    private final AuditClient audit;

    public NotificationOutcomes(RecallRepository recalls, AuditClient audit) {
        this.recalls = recalls;
        this.audit = audit;
    }

    public void on(NotificationSent e) {
        recalls.findNotification(e.notificationId()).filter(n -> n.tenantId().equals(e.tenantId()))
                .filter(n -> e.kind() == NotificationKind.INITIAL && n.status() == NotificationStatus.QUEUED)
                .ifPresent(n -> recalls.save(n.with(NotificationStatus.SENT, e.sentAt(), null, n.remindedAt())
                        .via(NotificationChannel.valueOf(e.channel().name()))));
    }

    /** A failed reminder leaves the notification as it was; the first message failing marks it FAILED. */
    public void on(NotificationFailed e) {
        recalls.findNotification(e.notificationId()).filter(n -> n.tenantId().equals(e.tenantId()))
                .ifPresent(n -> {
                    if (e.kind() == NotificationKind.INITIAL && n.status() == NotificationStatus.QUEUED) {
                        recalls.save(n.with(NotificationStatus.FAILED, null, null, null));
                    }
                    audit.record(new AuditEvent(e.failedAt(), n.tenantId(), "SYSTEM", "notification-service",
                            "notification.failed", "notification", n.notificationId(), "FAILED", null,
                            Map.of("recallId", n.recallId(), "kind", e.kind().name(), "error", e.lastError())));
                });
    }

    public void on(NotificationRead e) {
        recalls.findNotification(e.notificationId()).filter(n -> n.tenantId().equals(e.tenantId()))
                .filter(n -> n.status() == NotificationStatus.SENT || n.status() == NotificationStatus.QUEUED)
                .ifPresent(n -> recalls.save(withRead(n, e)));
    }

    private static Notification withRead(Notification n, NotificationRead e) {
        return n.with(NotificationStatus.READ, n.sentAt() == null ? e.readAt() : n.sentAt(), e.readAt(),
                n.remindedAt());
    }
}
