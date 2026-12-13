package io.github.muszkarol.recanta.notifications.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.NotificationRead;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.ReadLinks;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/** Read confirmations from the link in a message; {@code notification.read} goes out once per notification. */
@Transactional
public class ReadReceipts {

    private final NotificationPorts.DispatchStore dispatches;
    private final NotificationPorts.ReadStore reads;
    private final ReadLinks links;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final Clock clock;

    public ReadReceipts(NotificationPorts.DispatchStore dispatches, NotificationPorts.ReadStore reads,
            ReadLinks links, DomainEventPublisher events, AuditClient audit, Clock clock) {
        this.dispatches = dispatches;
        this.reads = reads;
        this.links = links;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    /** False for an unknown notification or a wrong token, so the endpoint reveals nothing. */
    public boolean confirm(String notificationId, String token) {
        if (!links.valid(notificationId, token)) {
            return false;
        }
        Optional<Dispatch> dispatch = dispatches.firstFor(notificationId);
        if (dispatch.isEmpty()) {
            return false;
        }
        Dispatch d = dispatch.get();
        Instant now = clock.instant();
        if (reads.markRead(d.tenantId(), notificationId, now)) {
            events.publish(Topics.NOTIFICATION_READ, EventEnvelope.of("notification.read", d.tenantId(), null,
                    new NotificationRead(d.tenantId(), notificationId, d.recallId(), d.recipientId(), now), now));
            audit.record(new AuditEvent(now, d.tenantId(), "USER", d.recipientId(), "notification.read",
                    "notification", notificationId, "OK", null, Map.of("recallId", d.recallId())));
        }
        return true;
    }
}
