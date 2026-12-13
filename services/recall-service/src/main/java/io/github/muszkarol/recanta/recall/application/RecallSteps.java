package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.RecallStateChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import io.github.muszkarol.recanta.contracts.events.RevocationOverdue;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.application.port.out.Mailer;
import io.github.muszkarol.recanta.recall.application.port.out.NotificationDelivery;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.application.port.out.RecipientDirectory;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationChannel;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallPlan;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import io.github.muszkarol.recanta.recall.domain.RevocationStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The work behind each workflow activity. Activities are retried, so every step can run twice without doing
 * anything twice. Time comes from the workflow, never from the wall clock, so timers and deadlines agree.
 */
public class RecallSteps {

    public record AssessResult(boolean personalData, long agents) {}

    /** @param nextDeadline earliest future ACK deadline of a pending revocation, if any */
    public record RevocationState(int pending, int overdueNow, @Nullable Instant nextDeadline) {}

    private static final Logger LOG = LoggerFactory.getLogger(RecallSteps.class);
    private static final int PAGE = 500;

    private final RecallRepository recalls;
    private final ImpactClient impact;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final RecipientDirectory directory;
    private final Mailer mailer;
    private final NotificationDelivery delivery;
    private final RecallSettings settings;
    private final RecallReviews reviews;

    public RecallSteps(RecallRepository recalls, ImpactClient impact, DomainEventPublisher events, AuditClient audit,
            RecipientDirectory directory, Mailer mailer, NotificationDelivery delivery, RecallSettings settings,
            RecallReviews reviews) {
        this.recalls = recalls;
        this.impact = impact;
        this.events = events;
        this.audit = audit;
        this.directory = directory;
        this.mailer = mailer;
        this.delivery = delivery;
        this.settings = settings;
        this.reviews = reviews;
    }

    public AssessResult assess(String recallId, Instant now) {
        Recall recall = load(recallId);
        ImpactClient.Impact result = recall.impactId() != null
                ? impact.get(recall.tenantId(), recall.impactId())
                : impact.compute(recall.tenantId(), recallId, recall.scope());
        if (recall.status() == RecallStatus.OPENED) {
            List<String> spaces = result.targets().stream().filter(t -> !t.derived())
                    .map(ImpactClient.Target::spaceId).distinct().sorted().toList();
            Recall assessed = recall.assessed(result.impactId(), result.hash(), spaces, now);
            recalls.save(assessed);
            reviews.requested(assessed, now);
            record(recall, "recall.assessed", "SYSTEM", "recall-workflow", now,
                    Map.of("impactId", result.impactId(), "hash", result.hash()));
        }
        return new AssessResult(result.summary().dataSubjects() > 0, result.summary().agents());
    }

    public void approved(String recallId, Instant now) {
        Recall recall = load(recallId);
        if (recall.status() == RecallStatus.ASSESSED) {
            Recall approved = recall.moveTo(RecallStatus.APPROVED, now);
            recalls.save(approved);
            String approvers = String.join(",", recall.approvals().stream().map(a -> a.actorId()).toList());
            stateChanged(approved, Topics.RECALL_APPROVED, "recall.approved", approvers, null, now);
            reviews.stateChanged(approved, ReviewStatus.APPROVED, null, null, null, now);
        }
    }

    /**
     * Publishes {@code knowledge.recalled}; catalog, indexing and retrieval block the knowledge from it. Versions
     * derived from answers that cited the knowledge are blocked too, but only the recall's own spaces are frozen.
     */
    public boolean contain(String recallId, Instant now) {
        Recall recall = load(recallId);
        RecallPlan plan = recall.plan();
        if (!plan.contain()) {
            return false;
        }
        if (recall.status() == RecallStatus.APPROVED) {
            List<ImpactClient.Target> targets = targets(recall);
            var payload = new KnowledgeRecalled(recall.tenantId(), recallId, recall.type(), recall.severity(),
                    targets.stream().map(ImpactClient.Target::documentId).distinct().sorted().toList(),
                    targets.stream().map(ImpactClient.Target::versionId).distinct().sorted().toList(),
                    targets.stream().flatMap(t -> t.chunkIds().stream()).sorted().toList(),
                    recall.replacementVersionId(), plan.freezeSpaces(), recall.spaceIds(), recall.reason(), now);
            events.publish(Topics.KNOWLEDGE_RECALLED,
                    EventEnvelope.of("knowledge.recalled", recall.tenantId(), null, payload, now));
            recalls.save(recall.moveTo(RecallStatus.CONTAINED, now));
            record(recall, "recall.contained", "SYSTEM", "recall-workflow", now,
                    Map.of("versions", Integer.toString(payload.versionIds().size()),
                            "derivedVersions", String.join(",", targets.stream().filter(ImpactClient.Target::derived)
                                    .map(ImpactClient.Target::versionId).toList()),
                            "frozenSpaces", plan.freezeSpaces() ? String.join(",", recall.spaceIds()) : ""));
        }
        return true;
    }

    /** One revocation per agent that saw the knowledge and per recalled document. */
    public int issueRevocations(String recallId, Instant now) {
        Recall recall = load(recallId);
        Set<String> existing = new HashSet<>();
        recalls.revocations(recallId).forEach(r -> existing.add(r.agentId() + "|" + r.documentId()));
        Map<String, List<ImpactClient.Target>> byDocument = new LinkedHashMap<>();
        targets(recall).forEach(t -> byDocument.computeIfAbsent(t.documentId(), d -> new ArrayList<>()).add(t));
        Instant deadline = now.plus(settings.ackDeadline(recall.severity()));
        int issued = 0;
        for (ImpactClient.Exposure agent : exposures(recall, null, "AGENT")) {
            for (var doc : byDocument.entrySet()) {
                if (!existing.add(agent.partyId() + "|" + doc.getKey())) {
                    continue;
                }
                var revocation = new Revocation(Ids.newId("rev", now), recall.tenantId(), recallId, agent.partyId(),
                        recall.type(), recall.severity(), doc.getKey(),
                        doc.getValue().stream().map(ImpactClient.Target::versionId).sorted().toList(),
                        doc.getValue().stream().flatMap(t -> t.chunkIds().stream()).sorted().toList(),
                        recall.replacementVersionId(), now, deadline, RevocationStatus.ISSUED, null, null);
                recalls.save(revocation);
                var payload = new RevocationIssued(recall.tenantId(), revocation.revocationId(), recallId,
                        revocation.agentId(), recall.type(), recall.severity(), revocation.documentId(),
                        revocation.versionIds(), revocation.chunkIds(), revocation.replacementVersionId(), now,
                        deadline);
                events.publish(Topics.REVOCATION_ISSUED,
                        EventEnvelope.of("revocation.issued", recall.tenantId(), null, payload, now));
                issued++;
            }
        }
        record(recall, "recall.revocations_issued", "SYSTEM", "recall-workflow", now,
                Map.of("issued", Integer.toString(issued), "deadline", deadline.toString()));
        return issued;
    }

    /** Drafts one notification per person at or above the plan's level; nothing is sent yet. */
    public int prepareNotifications(String recallId, Instant now) {
        Recall recall = load(recallId);
        Set<String> existing = new HashSet<>();
        recalls.notifications(recallId).forEach(n -> existing.add(n.recipientId()));
        ExposureLevel from = recall.plan().notifyFrom();
        int drafted = 0;
        for (String type : List.of("USER", "EXTERNAL")) {
            for (ImpactClient.Exposure person : exposures(recall, from, type)) {
                if (!existing.add(person.partyId())) {
                    continue;
                }
                Optional<String> email = type.equals("USER")
                        ? directory.email(recall.tenantId(), person.partyId()) : Optional.empty();
                recalls.save(new Notification(Ids.newId("ntf", now), recall.tenantId(), recallId, person.partyId(),
                        type, person.level(), person.answerIds(),
                        email.isPresent() ? NotificationChannel.EMAIL : NotificationChannel.EXPORT,
                        email.orElse(null), NotificationStatus.DRAFT, null, null, null));
                drafted++;
            }
        }
        if (recall.status() == RecallStatus.APPROVED || recall.status() == RecallStatus.CONTAINED) {
            recalls.save(recall.moveTo(RecallStatus.NOTIFYING, now));
        }
        record(recall, "recall.notifications_drafted", "SYSTEM", "recall-workflow", now,
                Map.of("drafted", Integer.toString(drafted)));
        return drafted;
    }

    public int sendNotifications(String recallId, Instant now) {
        Recall recall = load(recallId);
        int sent = 0;
        for (Notification n : recalls.notifications(recallId)) {
            if (n.status() != NotificationStatus.DRAFT) {
                continue;
            }
            if (n.channel() == NotificationChannel.EXPORT || n.address() == null) {
                recalls.save(n.with(NotificationStatus.EXPORTED, now, null, null));
                continue;
            }
            try {
                NotificationStatus status = delivery.send(recall, n, NotificationKind.INITIAL);
                recalls.save(n.with(status, status == NotificationStatus.SENT ? now : null, null, null));
                sent++;
            } catch (RuntimeException e) {
                LOG.warn("Notification {} of recall {} failed: {}", n.notificationId(), recallId, e.getMessage());
                recalls.save(n.with(NotificationStatus.FAILED, null, null, null));
            }
        }
        record(recall, "recall.notifications_sent", "SYSTEM", "recall-workflow", now,
                Map.of("sent", Integer.toString(sent)));
        return sent;
    }

    public void monitoring(String recallId, Instant now) {
        Recall recall = load(recallId);
        if (!recall.status().isFinal() && recall.status() != RecallStatus.MONITORING) {
            recalls.save(recall.moveTo(RecallStatus.MONITORING, now));
            record(recall, "recall.monitoring", "SYSTEM", "recall-workflow", now, Map.of());
        }
    }

    public RevocationState revocationState(String recallId, Instant now) {
        int pending = 0;
        int overdue = 0;
        Instant next = null;
        for (Revocation r : recalls.revocations(recallId)) {
            if (r.status() == RevocationStatus.ACKED) {
                continue;
            }
            pending++;
            if (r.status() == RevocationStatus.ISSUED) {
                if (!r.ackDeadline().isAfter(now)) {
                    overdue++;
                } else if (next == null || r.ackDeadline().isBefore(next)) {
                    next = r.ackDeadline();
                }
            }
        }
        return new RevocationState(pending, overdue, next);
    }

    /** Escalation: retrieval suspends the agent's grants until it acknowledges. */
    public int markOverdue(String recallId, Instant now) {
        Recall recall = load(recallId);
        int marked = 0;
        for (Revocation r : recalls.revocations(recallId)) {
            if (r.status() == RevocationStatus.ISSUED && !r.ackDeadline().isAfter(now)) {
                recalls.save(r.overdue());
                var payload = new RevocationOverdue(r.tenantId(), r.revocationId(), recallId, r.agentId(),
                        r.ackDeadline(), now);
                events.publish(Topics.REVOCATION_OVERDUE,
                        EventEnvelope.of("revocation.overdue", r.tenantId(), null, payload, now));
                record(recall, "revocation.overdue", "SYSTEM", "recall-workflow", now,
                        Map.of("revocationId", r.revocationId(), "agentId", r.agentId()));
                marked++;
            }
        }
        return marked;
    }

    public int remindUnread(String recallId, Instant now) {
        Recall recall = load(recallId);
        int reminded = 0;
        for (Notification n : recalls.notifications(recallId)) {
            if (n.status() == NotificationStatus.SENT && n.remindedAt() == null) {
                try {
                    delivery.send(recall, n, NotificationKind.REMINDER);
                    recalls.save(n.with(NotificationStatus.SENT, n.sentAt(), null, now));
                    reminded++;
                } catch (RuntimeException e) {
                    LOG.warn("Reminder {} failed: {}", n.notificationId(), e.getMessage());
                }
            }
        }
        record(recall, "recall.reminders_sent", "SYSTEM", "recall-workflow", now,
                Map.of("reminded", Integer.toString(reminded)));
        return reminded;
    }

    /** GDPR Art. 33: the DPO decides; the system only keeps the 72-hour clock visible. */
    public void breachReminder(String recallId, long hoursLeft, Instant now) {
        Recall recall = load(recallId);
        if (settings.dpoEmail() != null) {
            mailer.send(settings.dpoEmail(), "GDPR breach clock: " + hoursLeft + " h left for recall " + recallId,
                    "Recall " + recallId + " (" + recall.type() + ", " + recall.severity() + ") was identified at "
                            + recall.awarenessAt() + ". The 72-hour notification deadline is "
                            + recall.breachDeadline() + ".\nReason: " + recall.reason());
        }
        record(recall, "recall.breach_clock", "SYSTEM", "recall-workflow", now,
                Map.of("hoursLeft", Long.toString(hoursLeft), "deadline", recall.breachDeadline().toString()));
    }

    public void close(String recallId, String actorId, String reason, Instant now) {
        finish(recallId, RecallStatus.CLOSED, actorId, reason, now);
    }

    public void cancel(String recallId, String actorId, String reason, Instant now) {
        finish(recallId, RecallStatus.CANCELLED, actorId, reason, now);
    }

    private void finish(String recallId, RecallStatus status, String actorId, String reason, Instant now) {
        Recall recall = load(recallId);
        if (recall.status().isFinal()) {
            return;
        }
        Recall done = recall.finish(status, actorId, reason, now);
        recalls.save(done);
        if (recall.status() == RecallStatus.ASSESSED) {
            reviews.stateChanged(done, ReviewStatus.WITHDRAWN, null, null, null, now);
        }
        stateChanged(done, Topics.RECALL_CLOSED, "recall." + status.name().toLowerCase(), actorId, reason, now);
    }

    private List<ImpactClient.Target> targets(Recall recall) {
        return impact.get(recall.tenantId(), requireImpact(recall)).targets().stream()
                .sorted(Comparator.comparing(ImpactClient.Target::versionId)).toList();
    }

    private List<ImpactClient.Exposure> exposures(Recall recall, @Nullable ExposureLevel minLevel, String type) {
        String impactId = requireImpact(recall);
        List<ImpactClient.Exposure> all = new ArrayList<>();
        int page = 0;
        while (true) {
            ImpactClient.ExposurePage p = impact.exposures(recall.tenantId(), impactId, minLevel, type, page, PAGE);
            all.addAll(p.items());
            if (p.items().isEmpty() || all.size() >= p.total()) {
                return all;
            }
            page++;
        }
    }

    private static String requireImpact(Recall recall) {
        if (recall.impactId() == null) {
            throw new IllegalStateException("Recall " + recall.recallId() + " has no impact report yet");
        }
        return recall.impactId();
    }

    private Recall load(String recallId) {
        return recalls.find(recallId).orElseThrow(() -> new IllegalStateException("Unknown recall " + recallId));
    }

    private void stateChanged(Recall recall, String topic, String type, String actorId, @Nullable String reason,
            Instant now) {
        var payload = new RecallStateChanged(recall.tenantId(), recall.recallId(), recall.type(), recall.severity(),
                recall.status().name(), actorId, reason, now);
        events.publish(topic, EventEnvelope.of(type, recall.tenantId(), null, payload, now));
        record(recall, type, actorId.startsWith("recall-") ? "SYSTEM" : "USER", actorId, now,
                reason == null ? Map.of() : Map.of("reason", reason));
    }

    private void record(Recall recall, String action, String actorType, String actorId, Instant now,
            Map<String, String> details) {
        audit.record(new AuditEvent(now, recall.tenantId(), actorType, actorId, action, "recall", recall.recallId(),
                "OK", null, details));
    }
}
