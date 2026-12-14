package io.github.muszkarol.recanta.recall.support;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.application.port.out.Mailer;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.application.port.out.RecipientDirectory;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;

/** Thread-safe doubles for every outbound port; workflow activities run on worker threads. */
public class InMemoryRecall implements RecallRepository, ImpactClient, RecipientDirectory, Mailer,
        DomainEventPublisher, AuditClient {

    public record Mail(String to, String subject, String body) {}

    public record Published(String topic, EventEnvelope<?> event) {}

    public final Map<String, Recall> recalls = new ConcurrentHashMap<>();
    public final Map<String, Revocation> revocations = new ConcurrentHashMap<>();
    public final Map<String, Notification> notifications = new ConcurrentHashMap<>();
    public final Map<String, List<String>> corrected = new ConcurrentHashMap<>();
    public final Map<String, ApprovedRemediation> approvals = new ConcurrentHashMap<>();
    public final Map<String, String> emails = new ConcurrentHashMap<>();
    public final List<Mail> mails = new CopyOnWriteArrayList<>();
    public final List<Published> events = new CopyOnWriteArrayList<>();
    public final List<AuditEvent> audit = new CopyOnWriteArrayList<>();
    public final List<Exposure> exposures = new CopyOnWriteArrayList<>();
    public final List<Target> targets = new CopyOnWriteArrayList<>();
    public volatile long dataSubjects;
    public volatile int computations;

    public void target(String spaceId, String documentId, String versionId, String... chunkIds) {
        targets.add(new Target(spaceId, documentId, versionId, List.of(chunkIds), 0, List.of()));
    }

    public void derivedTarget(String spaceId, String documentId, String versionId, String viaAnswerId,
            String... chunkIds) {
        targets.add(new Target(spaceId, documentId, versionId, List.of(chunkIds), 1, List.of(viaAnswerId)));
    }

    public void exposure(String type, String partyId, ExposureLevel level, String... answerIds) {
        Instant at = Instant.parse("2026-11-01T10:00:00Z");
        exposures.add(new Exposure(type, partyId, level, List.of(answerIds), List.of("support-bot"), 1, at, at));
    }

    public List<String> topics() {
        return events.stream().map(Published::topic).toList();
    }

    public List<Mail> mailsTo(String address) {
        return mails.stream().filter(m -> m.to().equals(address)).toList();
    }

    // RecallRepository

    @Override
    public void save(Recall recall) {
        recalls.put(recall.recallId(), recall);
    }

    @Override
    public Optional<Recall> find(String tenantId, String recallId) {
        return find(recallId).filter(r -> r.tenantId().equals(tenantId));
    }

    @Override
    public Optional<Recall> find(String recallId) {
        return Optional.ofNullable(recalls.get(recallId));
    }

    @Override
    public List<Recall> list(String tenantId, @Nullable RecallStatus status, int limit) {
        return recalls.values().stream().filter(r -> r.tenantId().equals(tenantId))
                .filter(r -> status == null || r.status() == status)
                .sorted(Comparator.comparing(Recall::openedAt).reversed()).limit(limit).toList();
    }

    @Override
    public void save(Revocation revocation) {
        revocations.put(revocation.revocationId(), revocation);
    }

    @Override
    public Optional<Revocation> findRevocation(String tenantId, String revocationId) {
        return Optional.ofNullable(revocations.get(revocationId)).filter(r -> r.tenantId().equals(tenantId));
    }

    @Override
    public List<Revocation> revocations(String recallId) {
        return revocations.values().stream().filter(r -> r.recallId().equals(recallId))
                .sorted(Comparator.comparing(Revocation::revocationId)).toList();
    }

    @Override
    public List<Revocation> revocationsForAgent(String tenantId, String agentId, @Nullable String afterId,
            int limit) {
        return revocations.values().stream()
                .filter(r -> r.tenantId().equals(tenantId) && r.agentId().equals(agentId))
                .filter(r -> afterId == null || r.revocationId().compareTo(afterId) > 0)
                .sorted(Comparator.comparing(Revocation::revocationId)).limit(limit).toList();
    }

    @Override
    public void save(Notification notification) {
        notifications.put(notification.notificationId(), notification);
    }

    @Override
    public boolean markCorrected(Notification n, String runId, List<String> answerIds, Instant at) {
        return corrected.putIfAbsent(n.notificationId(), List.copyOf(answerIds)) == null;
    }

    @Override
    public boolean saveApprovedRemediation(ApprovedRemediation approval, Instant at) {
        return approvals.putIfAbsent(approval.runId(), approval) == null;
    }

    @Override
    public List<ApprovedRemediation> remediationsToSend(int limit) {
        Set<NotificationStatus> delivered = Set.of(NotificationStatus.QUEUED, NotificationStatus.SENT,
                NotificationStatus.READ);
        return approvals.values().stream()
                .filter(a -> notifications.values().stream().anyMatch(n -> n.recallId().equals(a.recallId())
                        && delivered.contains(n.status()) && !corrected.containsKey(n.notificationId())
                        && n.answerIds().stream().anyMatch(a.answerIds()::contains)))
                .sorted(Comparator.comparing(ApprovedRemediation::runId)).limit(limit).toList();
    }

    @Override
    public Optional<Notification> findNotification(String notificationId) {
        return Optional.ofNullable(notifications.get(notificationId));
    }

    @Override
    public List<Notification> notifications(String recallId) {
        return notifications.values().stream().filter(n -> n.recallId().equals(recallId))
                .sorted(Comparator.comparing(Notification::notificationId)).toList();
    }

    // ImpactClient

    @Override
    public Impact compute(String tenantId, String recallId, RecallScope scope) {
        computations++;
        return impact();
    }

    @Override
    public Impact get(String tenantId, String impactId) {
        return impact();
    }

    @Override
    public ExposurePage exposures(String tenantId, String impactId, @Nullable ExposureLevel minLevel,
            @Nullable String type, int page, int size) {
        List<Exposure> matching = exposures.stream()
                .filter(e -> type == null || e.type().equals(type))
                .filter(e -> minLevel == null || e.level().compareTo(minLevel) >= 0)
                .toList();
        int from = Math.min(page * size, matching.size());
        int to = Math.min(from + size, matching.size());
        return new ExposurePage(matching.subList(from, to), page, size, matching.size());
    }

    private Impact impact() {
        Map<String, Long> counts = new HashMap<>();
        exposures.forEach(e -> counts.merge(e.level().name(), 1L, Long::sum));
        long agents = exposures.stream().filter(e -> e.type().equals("AGENT")).count();
        long users = exposures.stream().filter(e -> e.type().equals("USER")).count();
        long external = exposures.stream().filter(e -> e.type().equals("EXTERNAL")).count();
        return new Impact("imp_1", "a".repeat(64), List.copyOf(targets), new Summary(agents, users, external, 0, 0, 0,
                0, dataSubjects, dataSubjects > 0 ? List.of("CONTACT") : List.of(), counts, 0, false),
                Instant.parse("2026-12-01T00:00:00Z"));
    }

    // RecipientDirectory, Mailer, events, audit

    @Override
    public Optional<String> email(String tenantId, String subjectId) {
        return Optional.ofNullable(emails.get(subjectId));
    }

    @Override
    public void send(String to, String subject, String body) {
        mails.add(new Mail(to, subject, body));
    }

    @Override
    public void publish(String topic, EventEnvelope<?> event) {
        events.add(new Published(topic, event));
    }

    @Override
    public void record(AuditEvent event) {
        audit.add(event);
    }

    public List<String> auditActions() {
        List<String> actions = new ArrayList<>();
        audit.forEach(a -> actions.add(a.action()));
        return Collections.unmodifiableList(actions);
    }
}
