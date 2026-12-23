package io.github.muszkarol.recanta.notifications.application;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.Message;
import io.github.muszkarol.recanta.notifications.domain.Template;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public final class NotificationPorts {

    private NotificationPorts() {}

    public interface TemplateStore {

        void save(Template template);

        Optional<Template> find(String tenantId, String templateId);

        Optional<Template> approved(String tenantId, RecallType type);

        List<Template> list(String tenantId);

        int nextVersion(String tenantId, RecallType type);
    }

    public interface DispatchStore {

        /** False when the same notification and kind was already requested. */
        boolean insert(Dispatch dispatch);

        /** Leases due dispatches so that parallel replicas do not send the same message twice. */
        List<Dispatch> claimDue(Instant now, Duration lease, int limit);

        /** Records an outcome only while the dispatch is still pending. */
        boolean save(Dispatch dispatch);

        Optional<Dispatch> firstFor(String notificationId);

        List<Dispatch> forRecall(String tenantId, String recallId);
    }

    public interface ReadStore {

        /** True only the first time. */
        boolean markRead(String tenantId, String notificationId, Instant at);

        boolean isRead(String notificationId);
    }

    public interface Directory {

        Optional<Contact> contact(String tenantId, String subjectId);
    }

    public interface ChannelSender {

        NotificationChannel channel();

        /** Throws when the channel did not accept the message. */
        void send(String tenantId, Contact contact, Message message);
    }
}
