package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationOverdue;
import io.github.muszkarol.recanta.retrieval.application.port.in.GrantRequest;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessGraph;
import io.github.muszkarol.recanta.retrieval.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import io.github.muszkarol.recanta.retrieval.domain.GrantException.Code;
import io.github.muszkarol.recanta.retrieval.domain.GrantException;
import io.github.muszkarol.recanta.retrieval.domain.GrantStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grant lifecycle in the MVP (grant-service in phase 2). Stewards of every covered space request and approve;
 * activation writes the {@code consumer} relation with the expiry as the OpenFGA condition.
 */
@Transactional
public class GrantService {

    private final GrantRepository grants;
    private final AccessGraph graph;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final AllowedSpacesCache cache;
    private final Clock clock;

    public GrantService(GrantRepository grants, AccessGraph graph, DomainEventPublisher events, AuditClient audit,
            AllowedSpacesCache cache, Clock clock) {
        this.grants = grants;
        this.graph = graph;
        this.events = events;
        this.audit = audit;
        this.cache = cache;
        this.clock = clock;
    }

    public Grant request(CallerContext caller, GrantRequest r) {
        requireSteward(caller, r.spaceIds());
        Instant now = clock.instant();
        Grant grant = Grant.request(Ids.newId("grt", now), caller.tenantId(), r.agentId(), r.spaceIds(),
                r.purposes(), r.maxLevel(), r.anonymization(), r.allowedModels(), r.maxChunks(), r.expiresAt(),
                caller.subjectId(), now);
        grants.save(grant);
        audit(caller, "grant.requested", grant, Map.of("agent", grant.agentId(), "maxLevel",
                String.valueOf(grant.maxLevel())));
        return grant;
    }

    public Grant approve(CallerContext caller, String grantId) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        Instant now = clock.instant();
        Grant approved = grant.approve(caller.subjectId(), now);
        grants.save(approved);
        if (approved.holdsConsumerRelation()) {
            syncConsumer(approved);
            changed(approved, "APPROVED", "approved by " + String.join(", ", approved.approvals()), now);
        }
        audit(caller, "grant.approved", approved, Map.of("status", approved.status().name()));
        return approved;
    }

    public Grant revoke(CallerContext caller, String grantId, String reason) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        Instant now = clock.instant();
        boolean hadRelation = grant.holdsConsumerRelation();
        Grant revoked = grant.revoke(reason, now);
        grants.save(revoked);
        if (hadRelation) {
            syncConsumer(revoked);
        }
        changed(revoked, "REVOKED", reason, now);
        audit(caller, "grant.revoked", revoked, Map.of("reason", reason));
        return revoked;
    }

    /** Kill switch for one agent: requests stop at once, the relation stays so reinstating needs no new approval. */
    public Grant suspend(CallerContext caller, String grantId, String reason) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        Instant now = clock.instant();
        Grant suspended = grant.suspend(reason, now);
        grants.save(suspended);
        changed(suspended, "SUSPENDED", reason, now);
        audit(caller, "grant.suspended", suspended, Map.of("reason", reason));
        return suspended;
    }

    public Grant reinstate(CallerContext caller, String grantId) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        Instant now = clock.instant();
        Grant active = grant.reinstate(now);
        grants.save(active);
        changed(active, "REINSTATED", "reinstated by " + caller.subjectId(), now);
        audit(caller, "grant.reinstated", active, Map.of());
        return active;
    }

    /** An agent that misses a revocation deadline loses access until it acknowledges (recall escalation). */
    public void suspendForOverdueRevocation(RevocationOverdue e) {
        Instant now = clock.instant();
        for (Grant grant : grants.findByAgent(e.tenantId(), e.agentId())) {
            if (grant.status() == GrantStatus.ACTIVE) {
                Grant suspended = grant.suspend(overdueReason(e.revocationId()), now);
                grants.save(suspended);
                changed(suspended, "SUSPENDED", suspended.statusReason(), now);
                systemAudit(e.tenantId(), "grant.suspended", suspended, Map.of("revocationId", e.revocationId(),
                        "recallId", e.recallId()));
            }
        }
    }

    /** Lifts only the suspensions caused by this revocation; a steward's own suspension stays. */
    public void reinstateAfterAck(RevocationAcked e) {
        Instant now = clock.instant();
        String reason = overdueReason(e.revocationId());
        for (Grant grant : grants.findByAgent(e.tenantId(), e.agentId())) {
            if (grant.status() == GrantStatus.SUSPENDED && reason.equals(grant.statusReason())
                    && grant.expiresAt().isAfter(now)) {
                Grant active = grant.reinstate(now);
                grants.save(active);
                changed(active, "REINSTATED", "revocation " + e.revocationId() + " acknowledged", now);
                systemAudit(e.tenantId(), "grant.reinstated", active, Map.of("revocationId", e.revocationId()));
            }
        }
    }

    private void syncConsumer(Grant changed) {
        List<Grant> agentGrants = grants.findByAgent(changed.tenantId(), changed.agentId());
        for (String spaceId : changed.spaceIds()) {
            graph.setConsumer(changed.agentId(), spaceId, Grant.consumerExpiry(agentGrants, spaceId).orElse(null));
        }
    }

    static String overdueReason(String revocationId) {
        return "REVOCATION_OVERDUE:" + revocationId;
    }

    @Transactional(readOnly = true)
    public Grant get(CallerContext caller, String grantId) {
        Grant grant = require(caller, grantId);
        if (grant.spaceIds().stream().noneMatch(s -> graph.isSteward(caller.subjectId(), s))) {
            throw new GrantException(Code.NOT_FOUND, "Grant " + grantId + " not found");
        }
        return grant;
    }

    @Transactional(readOnly = true)
    public List<Grant> forAgent(CallerContext caller, String agentId) {
        return grants.findByAgent(caller.tenantId(), agentId).stream()
                .filter(g -> g.spaceIds().stream().anyMatch(s -> graph.isSteward(caller.subjectId(), s)))
                .toList();
    }

    private Grant require(CallerContext caller, String grantId) {
        return grants.findGrant(caller.tenantId(), grantId)
                .orElseThrow(() -> new GrantException(Code.NOT_FOUND, "Grant " + grantId + " not found"));
    }

    private void requireSteward(CallerContext caller, Collection<String> spaceIds) {
        for (String spaceId : spaceIds) {
            if (!graph.isSteward(caller.subjectId(), spaceId)) {
                throw new GrantException(Code.FORBIDDEN, "Steward role required on space " + spaceId);
            }
        }
    }

    private void changed(Grant grant, String change, String reason, Instant now) {
        cache.invalidateAll();
        var payload = new GrantChanged(grant.tenantId(), grant.id(), grant.agentId(), grant.spaceIds().stream()
                .sorted().toList(), change, reason, now);
        events.publish(Topics.GRANT_CHANGED, EventEnvelope.of("grant.changed", grant.tenantId(), null, payload, now));
    }

    private void systemAudit(String tenantId, String action, Grant grant, Map<String, String> details) {
        audit.record(new AuditEvent(clock.instant(), tenantId, "SYSTEM", "recall-escalation", action, "grant",
                grant.id(), "OK", null, details));
    }

    private void audit(CallerContext caller, String action, Grant grant, Map<String, String> details) {
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.actorType(),
                caller.subjectId(), action, "grant",
                grant.id(), "OK", null, details));
    }
}
