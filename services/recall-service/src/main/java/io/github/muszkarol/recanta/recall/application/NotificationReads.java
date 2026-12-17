package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.crypto.ReadLinks;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/** Read confirmations from the link in a notification email. */
@Transactional
public class NotificationReads {

    private final RecallRepository recalls;
    private final ReadLinks links;
    private final AuditClient audit;
    private final Clock clock;

    public NotificationReads(RecallRepository recalls, ReadLinks links, AuditClient audit, Clock clock) {
        this.recalls = recalls;
        this.links = links;
        this.audit = audit;
        this.clock = clock;
    }

    /** False for an unknown notification or a wrong token, so the endpoint reveals nothing. */
    public boolean confirm(String notificationId, String token) {
        if (!links.valid(notificationId, token)) {
            return false;
        }
        Notification n = recalls.findNotification(notificationId).orElse(null);
        if (n == null) {
            return false;
        }
        if (n.status() == NotificationStatus.SENT) {
            Instant now = clock.instant();
            recalls.save(n.with(NotificationStatus.READ, n.sentAt(), now, n.remindedAt()));
            audit.record(new AuditEvent(now, n.tenantId(), "USER", n.recipientId(), "notification.read",
                    "notification", notificationId, "OK", null, Map.of("recallId", n.recallId())));
        }
        return true;
    }
}
