package io.github.muszkarol.recanta.notifications.application;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

class InMemoryNotificationStore implements NotificationPorts.TemplateStore, NotificationPorts.DispatchStore,
        NotificationPorts.ReadStore {

    final Map<String, Template> templates = new ConcurrentHashMap<>();
    final Map<String, Dispatch> dispatches = new ConcurrentHashMap<>();
    final Map<String, Instant> reads = new ConcurrentHashMap<>();

    @Override
    public void save(Template template) {
        templates.put(template.templateId(), template);
    }

    @Override
    public Optional<Template> find(String tenantId, String templateId) {
        return Optional.ofNullable(templates.get(templateId)).filter(t -> t.tenantId().equals(tenantId));
    }

    @Override
    public Optional<Template> approved(String tenantId, RecallType type) {
        return templates.values().stream().filter(t -> t.tenantId().equals(tenantId) && t.recallType() == type
                && t.status() == TemplateStatus.APPROVED).findFirst();
    }

    @Override
    public List<Template> list(String tenantId) {
        return templates.values().stream().filter(t -> t.tenantId().equals(tenantId))
                .sorted(Comparator.comparing(Template::version).reversed()).toList();
    }

    @Override
    public int nextVersion(String tenantId, RecallType type) {
        return templates.values().stream().filter(t -> t.tenantId().equals(tenantId) && t.recallType() == type)
                .mapToInt(Template::version).max().orElse(0) + 1;
    }

    @Override
    public boolean insert(Dispatch dispatch) {
        boolean exists = dispatches.values().stream().anyMatch(d -> d.notificationId()
                .equals(dispatch.notificationId()) && d.kind() == dispatch.kind());
        if (exists) {
            return false;
        }
        dispatches.put(dispatch.dispatchId(), dispatch);
        return true;
    }

    @Override
    public List<Dispatch> claimDue(Instant now, Duration lease, int limit) {
        return dispatches.values().stream()
                .filter(d -> d.status() == DispatchStatus.PENDING && !d.nextAttemptAt().isAfter(now))
                .sorted(Comparator.comparing(Dispatch::nextAttemptAt)).limit(limit).toList();
    }

    @Override
    public boolean save(Dispatch dispatch) {
        Dispatch current = dispatches.get(dispatch.dispatchId());
        if (current == null || current.status() != DispatchStatus.PENDING) {
            return false;
        }
        dispatches.put(dispatch.dispatchId(), dispatch);
        return true;
    }

    @Override
    public Optional<Dispatch> firstFor(String notificationId) {
        return dispatches.values().stream().filter(d -> d.notificationId().equals(notificationId))
                .min(Comparator.comparing(Dispatch::createdAt));
    }

    @Override
    public List<Dispatch> forRecall(String tenantId, String recallId) {
        return dispatches.values().stream().filter(d -> d.tenantId().equals(tenantId)
                && d.recallId().equals(recallId)).sorted(Comparator.comparing(Dispatch::dispatchId)).toList();
    }

    @Override
    public boolean markRead(String tenantId, String notificationId, Instant at) {
        return reads.putIfAbsent(notificationId, at) == null;
    }

    @Override
    public boolean isRead(String notificationId) {
        return reads.containsKey(notificationId);
    }

    Dispatch only() {
        assert dispatches.size() == 1;
        return dispatches.values().iterator().next();
    }
}
