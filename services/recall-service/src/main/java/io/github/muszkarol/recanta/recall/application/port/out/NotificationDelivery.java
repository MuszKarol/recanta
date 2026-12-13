package io.github.muszkarol.recanta.recall.application.port.out;

import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.recall.application.NotificationTemplates;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;

/** Sends person notifications: by email from this service, or through notification-service. */
public interface NotificationDelivery {

    /** What the person will receive, for the steward's review before anything is sent. */
    NotificationTemplates.Message preview(Recall recall, Notification n);

    /** SENT when delivered here, QUEUED when handed over; throws when the message could not go out. */
    NotificationStatus send(Recall recall, Notification n, NotificationKind kind);

    /** Follows a sent notification with corrected answers; throws when the message could not go out. */
    void correct(Recall recall, Notification n, String corrections);
}
