package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.TimelineEntry;
import io.github.muszkarol.recanta.compliance.domain.TimelineKind;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.NotificationRead;
import io.github.muszkarol.recanta.contracts.events.NotificationSent;
import io.github.muszkarol.recanta.contracts.events.RecallStateChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import java.util.HashMap;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the recall events that document the measures taken, and opens a pending report for every LEAK recall.
 * Whether the leak concerns personal data is known only once the reach is computed.
 */
@Transactional
public class TimelineRecorder {

    private static final String WORKFLOW = "recall-workflow";

    private final CompliancePorts.TimelineStore timeline;
    private final CompliancePorts.ReportStore reports;

    public TimelineRecorder(CompliancePorts.TimelineStore timeline, CompliancePorts.ReportStore reports) {
        this.timeline = timeline;
        this.reports = reports;
    }

    public void opened(String eventId, RecallStateChanged e) {
        Map<String, String> details = new HashMap<>(Map.of("type", e.type().name(), "severity",
                e.severity().name()));
        if (e.reason() != null) {
            details.put("reason", e.reason());
        }
        append(eventId, e.tenantId(), e.recallId(), TimelineKind.RECALL_OPENED, e, details);
        if (e.type() == RecallType.LEAK) {
            reports.createIfAbsent(BreachReport.pending(Ids.newId("brp", e.changedAt()), e.tenantId(), e.recallId(),
                    e.changedAt()));
        }
    }

    public void approved(String eventId, RecallStateChanged e) {
        append(eventId, e.tenantId(), e.recallId(), TimelineKind.RECALL_APPROVED, e, Map.of());
    }

    public void closed(String eventId, RecallStateChanged e) {
        Map<String, String> details = new HashMap<>(Map.of("status", e.status()));
        if (e.reason() != null) {
            details.put("reason", e.reason());
        }
        append(eventId, e.tenantId(), e.recallId(), TimelineKind.RECALL_CLOSED, e, details);
    }

    public void contained(String eventId, KnowledgeRecalled e) {
        timeline.append(new TimelineEntry(eventId, e.tenantId(), e.recallId(), null, TimelineKind.KNOWLEDGE_CONTAINED,
                e.recalledAt(), WORKFLOW, Map.of("chunks", Integer.toString(e.chunkIds().size()),
                        "versions", Integer.toString(e.versionIds().size()),
                        "freezeSpaces", Boolean.toString(e.freezeSpaces()),
                        "spaceIds", String.join(",", e.spaceIds()))));
    }

    public void revocationIssued(String eventId, RevocationIssued e) {
        timeline.append(new TimelineEntry(eventId, e.tenantId(), e.recallId(), e.revocationId(),
                TimelineKind.REVOCATION_ISSUED, e.issuedAt(), WORKFLOW, Map.of("party", e.agentId(),
                        "chunks", Integer.toString(e.chunkIds().size()), "ackDeadline", e.ackDeadline().toString())));
    }

    public void revocationAcked(String eventId, RevocationAcked e) {
        timeline.append(new TimelineEntry(eventId, e.tenantId(), timeline.recallOfRevocation(e.tenantId(),
                e.revocationId()), e.revocationId(), TimelineKind.REVOCATION_ACKED, e.ackedAt(), e.agentId(),
                Map.of("party", e.agentId(), "removed", Integer.toString(e.removedCount()))));
    }

    public void notificationSent(String eventId, NotificationSent e) {
        timeline.append(new TimelineEntry(eventId, e.tenantId(), e.recallId(), null, TimelineKind.NOTIFICATION_SENT,
                e.sentAt(), WORKFLOW, Map.of("party", e.recipientId(), "channel", e.channel().name(),
                        "kind", e.kind().name(), "notificationId", e.notificationId())));
    }

    public void notificationRead(String eventId, NotificationRead e) {
        timeline.append(new TimelineEntry(eventId, e.tenantId(), e.recallId(), null, TimelineKind.NOTIFICATION_READ,
                e.readAt(), e.recipientId(), Map.of("party", e.recipientId(),
                        "notificationId", e.notificationId())));
    }

    private void append(String eventId, String tenantId, String recallId, TimelineKind kind, RecallStateChanged e,
            Map<String, String> details) {
        timeline.append(new TimelineEntry(eventId, tenantId, recallId, null, kind, e.changedAt(),
                e.actorId(), details));
    }
}
