package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.NotificationRequested;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.recall.application.port.out.NotificationDelivery;
import io.github.muszkarol.recanta.recall.application.port.out.TemplatePreviews;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import java.time.Clock;
import java.time.Instant;

/**
 * Phase 2 delivery: notification-service picks the channel, renders its approved template and answers read links.
 * The request goes through the outbox, in the same transaction as the status change.
 */
public class QueuedNotificationDelivery implements NotificationDelivery {

    private final DomainEventPublisher events;
    private final TemplatePreviews previews;
    private final Clock clock;

    public QueuedNotificationDelivery(DomainEventPublisher events, TemplatePreviews previews, Clock clock) {
        this.events = events;
        this.previews = previews;
        this.clock = clock;
    }

    @Override
    public NotificationTemplates.Message preview(Recall recall, Notification n) {
        return previews.preview(recall.tenantId(), recall.type(), NotificationTemplates.values(recall, n));
    }

    @Override
    public NotificationStatus send(Recall recall, Notification n, NotificationKind kind) {
        Instant now = clock.instant();
        events.publish(Topics.NOTIFICATION_REQUESTED, EventEnvelope.of("notification.requested", recall.tenantId(),
                null, new NotificationRequested(recall.tenantId(), n.notificationId(), recall.recallId(),
                        n.recipientId(), kind, recall.type(), recall.severity(), NotificationTemplates.values(recall, n),
                        now), now));
        return NotificationStatus.QUEUED;
    }

    @Override
    public void correct(Recall recall, Notification n, String corrections) {
        Instant now = clock.instant();
        events.publish(Topics.NOTIFICATION_REQUESTED, EventEnvelope.of("notification.requested", recall.tenantId(),
                null, new NotificationRequested(recall.tenantId(), n.notificationId(), recall.recallId(),
                        n.recipientId(), NotificationKind.CORRECTION, recall.type(), recall.severity(),
                        NotificationTemplates.values(recall, n, corrections), now), now));
    }
}
