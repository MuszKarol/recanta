package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.RecallStateChanged;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.recall.application.port.in.OpenRecall;
import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.application.port.out.NotificationDelivery;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.application.port.out.RecallWorkflows;
import io.github.muszkarol.recanta.recall.domain.Approval;
import io.github.muszkarol.recanta.recall.domain.ApprovalPolicy;
import io.github.muszkarol.recanta.recall.domain.ApprovalRole;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallException.Code;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * Human side of a recall: open, review the reach, approve, approve notifications, cancel, close. Decisions are
 * checked and recorded here, then signalled to the workflow, which owns the lifecycle.
 */
@Transactional(noRollbackFor = RecallException.class)
public class RecallService {

    public static final String WRITE_SCOPE = "recall:write";
    public static final String READ_SCOPE = "recall:read";
    public static final String APPROVE_SCOPE = "recall:approve";
    public static final String DPO_SCOPE = "recall:dpo";

    private final RecallRepository recalls;
    private final ImpactClient impact;
    private final RecallWorkflows workflows;
    private final Relations relations;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final NotificationDelivery delivery;
    private final RecallReviews reviews;
    private final Clock clock;

    public RecallService(RecallRepository recalls, ImpactClient impact, RecallWorkflows workflows,
            Relations relations, DomainEventPublisher events, AuditClient audit, NotificationDelivery delivery,
            RecallReviews reviews, Clock clock) {
        this.recalls = recalls;
        this.impact = impact;
        this.workflows = workflows;
        this.relations = relations;
        this.events = events;
        this.audit = audit;
        this.delivery = delivery;
        this.reviews = reviews;
        this.clock = clock;
    }

    public Recall open(CallerContext caller, OpenRecall r) {
        require(caller, WRITE_SCOPE);
        if (r.scope() == null || r.scope().targetsNothing()) {
            throw new RecallException(Code.INVALID, "Scope needs at least one version, document or space");
        }
        if (r.reason() == null || r.reason().isBlank() || r.type() == null || r.severity() == null) {
            throw new RecallException(Code.INVALID, "Type, severity and reason are required");
        }
        Instant now = clock.instant();
        Instant awareness = r.awarenessAt() == null ? now : r.awarenessAt();
        if (awareness.isAfter(now)) {
            throw new RecallException(Code.INVALID, "awarenessAt is in the future");
        }
        Recall recall = Recall.open(Ids.newId("rcl", now), caller.tenantId(), r.type(), r.severity(), r.reason(),
                r.scope(), r.replacementVersionId(), caller.subjectId(), awareness, now);
        recalls.save(recall);
        var payload = new RecallStateChanged(recall.tenantId(), recall.recallId(), recall.type(), recall.severity(),
                RecallStatus.OPENED.name(), caller.subjectId(), recall.reason(), now);
        events.publish(Topics.RECALL_OPENED, EventEnvelope.of("recall.opened", recall.tenantId(), null, payload, now));
        record(caller, "recall.opened", recall, Map.of("type", recall.type().name(),
                "severity", recall.severity().name(), "awarenessAt", awareness.toString()));
        workflows.start(recall);
        return recall;
    }

    @Transactional(readOnly = true)
    public Recall get(CallerContext caller, String recallId) {
        requireRead(caller);
        return load(caller, recallId);
    }

    @Transactional(readOnly = true)
    public List<Recall> list(CallerContext caller, @Nullable RecallStatus status, int limit) {
        requireRead(caller);
        return recalls.list(caller.tenantId(), status, Math.clamp(limit, 1, 200));
    }

    @Transactional(readOnly = true)
    public ImpactClient.Impact impact(CallerContext caller, String recallId) {
        requireRead(caller);
        Recall recall = load(caller, recallId);
        if (recall.impactId() == null) {
            throw new RecallException(Code.CONFLICT, "Reach of recall " + recallId + " is still being computed");
        }
        return impact.get(caller.tenantId(), recall.impactId());
    }

    @Transactional(readOnly = true)
    public ImpactClient.ExposurePage exposures(CallerContext caller, String recallId,
            @Nullable ExposureLevel minLevel, @Nullable String type, int page, int size) {
        String impactId = impact(caller, recallId).impactId();
        return impact.exposures(caller.tenantId(), impactId, minLevel, type, page, size);
    }

    /** Severity decides who approves; the person who opened the recall cannot approve it. */
    public Recall approve(CallerContext caller, String recallId) {
        require(caller, APPROVE_SCOPE);
        Recall recall = load(caller, recallId);
        if (recall.status() != RecallStatus.ASSESSED) {
            throw new RecallException(Code.CONFLICT, "Recall " + recallId + " is " + recall.status()
                    + "; only an assessed recall can be approved");
        }
        if (recall.openedBy().equals(caller.subjectId())) {
            throw new RecallException(Code.FORBIDDEN, "The person who opened a recall cannot approve it");
        }
        if (recall.approvals().stream().anyMatch(a -> a.actorId().equals(caller.subjectId()))) {
            throw new RecallException(Code.CONFLICT, "Already approved by " + caller.subjectId());
        }
        ApprovalRole role = ApprovalPolicy.nextRole(recall.severity(), recall.approvals(), roles(caller, recall));
        if (role == null) {
            throw new RecallException(Code.FORBIDDEN, "Recall " + recallId + " needs approval by "
                    + ApprovalPolicy.required(recall.severity()) + "; the caller holds none that is still open");
        }
        Instant now = clock.instant();
        Approval approval = new Approval(caller.subjectId(), role, now);
        Recall updated = recall.withApproval(approval, now);
        recalls.save(updated);
        record(caller, "recall.approval", updated, Map.of("role", role.name()));
        reviews.stateChanged(updated, ReviewStatus.OPEN, null, null, null, now);
        workflows.approve(recallId, approval);
        return updated;
    }

    /** An approver turns an assessed recall down; the workflow cancels it. */
    public Recall reject(CallerContext caller, String recallId, String reason) {
        Recall recall = load(caller, recallId);
        if (recall.status() != RecallStatus.ASSESSED) {
            throw new RecallException(Code.CONFLICT, "Recall " + recallId + " is " + recall.status()
                    + "; only an assessed recall can be rejected");
        }
        if (recall.openedBy().equals(caller.subjectId())) {
            throw new RecallException(Code.FORBIDDEN, "The person who opened a recall cannot reject it");
        }
        boolean approver = caller.hasScope(APPROVE_SCOPE) || caller.hasScope(DPO_SCOPE);
        if (!approver || roles(caller, recall).stream().noneMatch(ApprovalPolicy.required(recall.severity())::contains)) {
            throw new RecallException(Code.FORBIDDEN, "Only an approver of recall " + recallId + " can reject it");
        }
        record(caller, "recall.rejected", recall, Map.of("reason", reason));
        reviews.stateChanged(recall, ReviewStatus.REJECTED, caller.subjectId(), null, null, clock.instant());
        workflows.cancel(recallId, caller.subjectId(), "rejected: " + reason);
        return recall;
    }

    /**
     * Applies a decision made in review-service as if the reviewer had called this API with the scopes the review
     * forwarded; one the rules refuse is reported back with the reason.
     */
    public void onDecision(ReviewDecisionMade d) {
        if (d.kind() != ReviewKind.RECALL) {
            return;
        }
        var reviewer = new CallerContext(d.tenantId(), d.reviewerId(), null, "review-service", null, null, null,
                Set.copyOf(d.reviewerScopes()));
        try {
            if (d.approve()) {
                approve(reviewer, d.subjectId());
            } else {
                reject(reviewer, d.subjectId(), d.comment() == null ? "rejected in review" : d.comment());
            }
        } catch (RecallException e) {
            recalls.find(d.tenantId(), d.subjectId()).ifPresent(r -> reviews.stateChanged(r,
                    r.status() == RecallStatus.ASSESSED ? ReviewStatus.OPEN : ReviewStatus.WITHDRAWN, null,
                    d.reviewerId(), e.getMessage(), clock.instant()));
        }
    }

    public Recall cancel(CallerContext caller, String recallId, String reason) {
        require(caller, WRITE_SCOPE);
        Recall recall = load(caller, recallId);
        if (recall.status() != RecallStatus.OPENED && recall.status() != RecallStatus.ASSESSED) {
            throw new RecallException(Code.CONFLICT, "Only a recall that is not approved yet can be cancelled");
        }
        record(caller, "recall.cancel_requested", recall, Map.of("reason", reason));
        workflows.cancel(recallId, caller.subjectId(), reason);
        return recall;
    }

    /** The steward approves the template and a sample before anything goes out. */
    public Recall approveNotifications(CallerContext caller, String recallId) {
        require(caller, WRITE_SCOPE);
        Recall recall = load(caller, recallId);
        if (recall.status() != RecallStatus.NOTIFYING || recall.notificationsApprovedBy() != null) {
            throw new RecallException(Code.CONFLICT, "Recall " + recallId + " has no notifications waiting");
        }
        if (!roles(caller, recall).contains(ApprovalRole.STEWARD)) {
            throw new RecallException(Code.FORBIDDEN, "Steward role required on every affected space");
        }
        Instant now = clock.instant();
        Recall updated = recall.withNotificationsApprovedBy(caller.subjectId(), now);
        recalls.save(updated);
        record(caller, "recall.notifications_approved", updated, Map.of());
        workflows.approveNotifications(recallId, new Approval(caller.subjectId(), ApprovalRole.STEWARD, now));
        return updated;
    }

    public Recall close(CallerContext caller, String recallId, String reason) {
        require(caller, WRITE_SCOPE);
        Recall recall = load(caller, recallId);
        if (recall.status() != RecallStatus.MONITORING && recall.status() != RecallStatus.NOTIFYING) {
            throw new RecallException(Code.CONFLICT, "Recall " + recallId + " is " + recall.status());
        }
        if (!roles(caller, recall).contains(ApprovalRole.STEWARD)) {
            throw new RecallException(Code.FORBIDDEN, "Steward role required on every affected space");
        }
        record(caller, "recall.close_requested", recall, Map.of("reason", reason));
        workflows.close(recallId, caller.subjectId(), reason);
        return recall;
    }

    @Transactional(readOnly = true)
    public List<Revocation> revocations(CallerContext caller, String recallId) {
        requireRead(caller);
        load(caller, recallId);
        return recalls.revocations(recallId);
    }

    @Transactional(readOnly = true)
    public List<Notification> notifications(CallerContext caller, String recallId) {
        requireRead(caller);
        load(caller, recallId);
        return recalls.notifications(recallId);
    }

    /** The first drafted notification rendered as it would be sent, for the steward's review. */
    @Transactional(readOnly = true)
    public NotificationTemplates.Message sample(CallerContext caller, String recallId) {
        requireRead(caller);
        Recall recall = load(caller, recallId);
        Notification draft = recalls.notifications(recallId).stream()
                .filter(n -> n.status() == NotificationStatus.DRAFT).findFirst()
                .orElseThrow(() -> new RecallException(Code.NOT_FOUND, "No drafted notifications"));
        return delivery.preview(recall, draft);
    }

    private Set<ApprovalRole> roles(CallerContext caller, Recall recall) {
        Set<ApprovalRole> held = EnumSet.noneOf(ApprovalRole.class);
        List<String> spaces = recall.spaceIds();
        String user = RelationTuple.user(caller.subjectId());
        if (spaces.isEmpty() ? caller.hasScope(APPROVE_SCOPE) || caller.hasScope(WRITE_SCOPE)
                : spaces.stream().allMatch(s -> relations.check(user, "steward", RelationTuple.space(s)))) {
            held.add(ApprovalRole.STEWARD);
        }
        if (!spaces.isEmpty() && spaces.stream().allMatch(s -> relations.check(user, "owner", RelationTuple.space(s)))) {
            held.add(ApprovalRole.SPACE_OWNER);
        }
        if (caller.hasScope(DPO_SCOPE)) {
            held.add(ApprovalRole.DPO);
        }
        return held;
    }

    private Recall load(CallerContext caller, String recallId) {
        return recalls.find(caller.tenantId(), recallId)
                .orElseThrow(() -> new RecallException(Code.NOT_FOUND, "Recall " + recallId + " not found"));
    }

    private static void requireRead(CallerContext caller) {
        if (!caller.hasScope(READ_SCOPE) && !caller.hasScope(WRITE_SCOPE)) {
            throw new RecallException(Code.FORBIDDEN, "Token lacks scope " + READ_SCOPE);
        }
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.hasScope(scope)) {
            throw new RecallException(Code.FORBIDDEN, "Token lacks scope " + scope);
        }
    }

    private void record(CallerContext caller, String action, Recall recall, Map<String, String> details) {
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.actorType(),
                caller.subjectId(), action, "recall",
                recall.recallId(), "OK", null, details));
    }
}
