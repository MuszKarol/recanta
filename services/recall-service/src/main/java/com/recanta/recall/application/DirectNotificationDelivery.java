package com.recanta.recall.application;

import com.recanta.commons.crypto.ReadLinks;
import com.recanta.contracts.model.NotificationKind;
import com.recanta.recall.application.port.out.Mailer;
import com.recanta.recall.application.port.out.NotificationDelivery;
import com.recanta.recall.domain.Notification;
import com.recanta.recall.domain.NotificationStatus;
import com.recanta.recall.domain.Recall;

/** MVP delivery: templates shipped with this service, email only, read links answered here. */
public class DirectNotificationDelivery implements NotificationDelivery {

    private final NotificationTemplates templates;
    private final ReadLinks links;
    private final Mailer mailer;

    public DirectNotificationDelivery(NotificationTemplates templates, ReadLinks links, Mailer mailer) {
        this.templates = templates;
        this.links = links;
        this.mailer = mailer;
    }

    @Override
    public NotificationTemplates.Message preview(Recall recall, Notification n) {
        return templates.render(recall, n, links.link(n.notificationId()));
    }

    @Override
    public NotificationStatus send(Recall recall, Notification n, NotificationKind kind) {
        if (n.address() == null) {
            throw new IllegalStateException("No address for " + n.recipientId());
        }
        NotificationTemplates.Message m = preview(recall, n);
        mailer.send(n.address(), kind == NotificationKind.REMINDER ? "Reminder: " + m.subject() : m.subject(),
                m.body());
        return NotificationStatus.SENT;
    }

    @Override
    public void correct(Recall recall, Notification n, String corrections) {
        if (n.address() == null) {
            throw new IllegalStateException("No address for " + n.recipientId());
        }
        NotificationTemplates.Message m = templates.correction(recall, n, links.link(n.notificationId()),
                corrections);
        mailer.send(n.address(), m.subject(), m.body());
    }
}
