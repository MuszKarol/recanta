package io.github.muszkarol.recanta.notifications.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.contracts.events.NotificationFailed;
import io.github.muszkarol.recanta.contracts.events.NotificationSent;
import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.notifications.domain.ChannelChoice;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import io.github.muszkarol.recanta.notifications.domain.Message;
import io.github.muszkarol.recanta.notifications.domain.ReadLinks;
import io.github.muszkarol.recanta.notifications.domain.Template;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Sends due dispatches outside any transaction and records each outcome in its own. Within one attempt the
 * channels are tried in order, so a Slack outage falls back to email at once instead of after a retry delay.
 */
public class Dispatcher {

    private final NotificationPorts.DispatchStore dispatches;
    private final NotificationPorts.TemplateStore templates;
    private final NotificationPorts.ReadStore reads;
    private final NotificationPorts.Directory directory;
    private final Map<NotificationChannel, NotificationPorts.ChannelSender> senders;
    private final Function<String, List<NotificationChannel>> tenantOrder;
    private final ReadLinks links;
    private final RetryPolicy retry;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final TransactionOperations tx;
    private final Clock clock;
    private final Duration lease;
    private final int batchSize;

    public Dispatcher(NotificationPorts.DispatchStore dispatches, NotificationPorts.TemplateStore templates,
            NotificationPorts.ReadStore reads, NotificationPorts.Directory directory,
            List<NotificationPorts.ChannelSender> senders, Function<String, List<NotificationChannel>> tenantOrder,
            ReadLinks links, RetryPolicy retry, DomainEventPublisher events, AuditClient audit,
            TransactionOperations tx, Clock clock, Duration lease, int batchSize) {
        this.dispatches = dispatches;
        this.templates = templates;
        this.reads = reads;
        this.directory = directory;
        this.senders = new EnumMap<>(NotificationChannel.class);
        senders.forEach(s -> this.senders.put(s.channel(), s));
        this.tenantOrder = tenantOrder;
        this.links = links;
        this.retry = retry;
        this.events = events;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
        this.lease = lease;
        this.batchSize = batchSize;
    }

    public int batchSize() {
        return batchSize;
    }

    /** Returns how many dispatches were attempted. */
    public int dispatchDue() {
        List<Dispatch> due = dispatches.claimDue(clock.instant(), lease, batchSize);
        Map<String, Optional<Template>> approved = new HashMap<>();
        for (Dispatch d : due) {
            Optional<Template> template = approved.computeIfAbsent(d.tenantId() + "/" + d.recallType(),
                    k -> templates.approved(d.tenantId(), d.recallType()));
            Dispatch next = attempt(d, template);
            tx.executeWithoutResult(status -> record(next));
        }
        return due.size();
    }

    private Dispatch attempt(Dispatch d, Optional<Template> template) {
        Instant now = clock.instant();
        if (d.kind() == NotificationKind.REMINDER && reads.isRead(d.notificationId())) {
            return d.skipped(now);
        }
        if (template.isEmpty()) {
            return d.attemptFailed("No approved template for " + d.recallType(), retry, now);
        }
        Optional<Contact> contact;
        try {
            contact = directory.contact(d.tenantId(), d.recipientId());
        } catch (RuntimeException e) {
            return d.attemptFailed("Directory: " + e.getMessage(), retry, now);
        }
        if (contact.isEmpty() || !contact.get().reachable()) {
            return d.failed("No address for " + d.recipientId(), now);
        }
        List<NotificationChannel> order = ChannelChoice.order(contact.get(), tenantOrder.apply(d.tenantId()),
                senders.keySet());
        if (order.isEmpty()) {
            return d.failed("No enabled channel reaches " + d.recipientId(), now);
        }
        Message message = template.get().text().render(d.values(), links.link(d.notificationId()),
                d.kind() == NotificationKind.REMINDER);
        List<String> errors = new ArrayList<>();
        for (NotificationChannel channel : order) {
            try {
                senders.get(channel).send(d.tenantId(), contact.get(), message);
                return d.sent(channel, now);
            } catch (RuntimeException e) {
                errors.add(channel + ": " + e.getMessage());
            }
        }
        return d.attemptFailed(String.join("; ", errors), retry, now);
    }

    private void record(Dispatch d) {
        if (!dispatches.save(d)) {
            return;
        }
        Instant at = d.completedAt() == null ? clock.instant() : d.completedAt();
        if (d.status() == DispatchStatus.SENT) {
            events.publish(Topics.NOTIFICATION_SENT, EventEnvelope.of("notification.sent", d.tenantId(), null,
                    new NotificationSent(d.tenantId(), d.notificationId(), d.recallId(), d.recipientId(), d.kind(),
                            d.channel(), at), at));
            audit(d, "notification.sent", "OK", Map.of("channel", d.channel().name()), at);
        } else if (d.status() == DispatchStatus.FAILED) {
            String error = d.lastError() == null ? "unknown" : d.lastError();
            events.publish(Topics.NOTIFICATION_FAILED, EventEnvelope.of("notification.failed", d.tenantId(), null,
                    new NotificationFailed(d.tenantId(), d.notificationId(), d.recallId(), d.recipientId(), d.kind(),
                            d.attempts(), error, at), at));
            audit(d, "notification.failed", "FAILED", Map.of("attempts", Integer.toString(d.attempts()),
                    "error", error), at);
        }
    }

    private void audit(Dispatch d, String action, String decision, Map<String, String> extra, Instant at) {
        Map<String, String> attributes = new HashMap<>(extra);
        attributes.put("recallId", d.recallId());
        attributes.put("recipientId", d.recipientId());
        attributes.put("kind", d.kind().name());
        audit.record(new AuditEvent(at, d.tenantId(), "SYSTEM", "notification-service", action, "notification",
                d.notificationId(), decision, null, attributes));
    }
}
