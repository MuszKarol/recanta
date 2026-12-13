package io.github.muszkarol.recanta.grants.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.grants.application.GrantChanges.Actor;
import io.github.muszkarol.recanta.grants.application.port.in.GrantRequest;
import io.github.muszkarol.recanta.grants.application.port.out.AccessGraph;
import io.github.muszkarol.recanta.grants.application.port.out.AgentDirectory;
import io.github.muszkarol.recanta.grants.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantException.Code;
import io.github.muszkarol.recanta.grants.domain.GrantException;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grant lifecycle driven by people. Stewards of every covered space request, approve, suspend and revoke;
 * the agent must be registered and active, and may only be granted the purposes it declares.
 *
 * <p>Every check runs before the first write, so a refused change leaves nothing to roll back; that lets a review
 * decision be refused and reported inside the transaction that received it.
 */
@Transactional(noRollbackFor = GrantException.class)
public class Grants {

    public static final int MAX_LIST = 200;

    private final GrantRepository grants;
    private final AgentDirectory agents;
    private final AccessGraph graph;
    private final GrantChanges changes;
    private final boolean requireRegisteredAgent;
    private final Clock clock;

    public Grants(GrantRepository grants, AgentDirectory agents, AccessGraph graph, GrantChanges changes,
            boolean requireRegisteredAgent, Clock clock) {
        this.grants = grants;
        this.agents = agents;
        this.graph = graph;
        this.changes = changes;
        this.requireRegisteredAgent = requireRegisteredAgent;
        this.clock = clock;
    }

    public Grant request(CallerContext caller, GrantRequest r) {
        requireSteward(caller, r.spaceIds());
        requireUsableAgent(caller.tenantId(), r.agentId(), r.purposes());
        Instant now = clock.instant();
        Grant grant = Grant.request(Ids.newId("grt", now), caller.tenantId(), r.agentId(), r.spaceIds(),
                r.purposes(), r.maxLevel(), r.anonymization(), r.allowedModels(), r.maxChunks(), r.expiresAt(),
                caller.subjectId(), now);
        changes.store(grant, Actor.user(caller.subjectId()), "grant.requested", Map.of("agent", grant.agentId(),
                "maxLevel", String.valueOf(grant.maxLevel())));
        return grant;
    }

    /** Asks for the same terms until a later date; the current grant stays in force until the renewal is approved. */
    public Grant renew(CallerContext caller, String grantId, Instant expiresAt) {
        Grant current = require(caller, grantId);
        requireSteward(caller, current.spaceIds());
        requireUsableAgent(caller.tenantId(), current.agentId(), current.purposes());
        Instant now = clock.instant();
        Grant renewal = current.renewal(Ids.newId("grt", now), expiresAt, caller.subjectId(), now);
        changes.store(renewal, Actor.user(caller.subjectId()), "grant.requested", Map.of("agent",
                renewal.agentId(), "renewalOf", current.id()));
        return renewal;
    }

    public Grant approve(CallerContext caller, String grantId) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        requireUsableAgent(caller.tenantId(), grant.agentId(), grant.purposes());
        Instant now = clock.instant();
        Grant approved = grant.approve(caller.subjectId(), now);
        Actor actor = Actor.user(caller.subjectId());
        if (approved.status() != GrantStatus.ACTIVE) {
            changes.store(approved, actor, "grant.approved", Map.of("status", approved.status().name()));
            return approved;
        }
        changes.apply(grant, approved, actor, "grant.approved", "APPROVED", "approved by "
                + String.join(", ", approved.approvals()), Map.of("status", approved.status().name()));
        if (approved.renewalOf() != null) {
            grants.find(caller.tenantId(), approved.renewalOf()).filter(g -> !g.status().isFinal())
                    .ifPresent(old -> changes.apply(old, old.revoke("renewed by " + approved.id(), now), actor,
                            "grant.revoked", "REVOKED", "renewed by " + approved.id(), Map.of("renewedBy",
                                    approved.id())));
        }
        return approved;
    }

    /** Turns down a pending grant; it can no longer be approved. */
    public Grant reject(CallerContext caller, String grantId, String reason) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        if (grant.status() != GrantStatus.PENDING) {
            throw new GrantException(Code.CONFLICT, "Grant " + grantId + " is " + grant.status());
        }
        String note = "rejected by " + caller.subjectId() + ": " + reason;
        Grant rejected = grant.revoke(note, clock.instant());
        changes.apply(grant, rejected, Actor.user(caller.subjectId()), "grant.rejected", "REVOKED", note,
                Map.of("reason", reason), caller.subjectId());
        return rejected;
    }

    public Grant revoke(CallerContext caller, String grantId, String reason) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        Grant revoked = grant.revoke(reason, clock.instant());
        changes.apply(grant, revoked, Actor.user(caller.subjectId()), "grant.revoked", "REVOKED", reason,
                Map.of("reason", reason));
        return revoked;
    }

    /** Kill switch for one agent: requests stop at once, the relation stays so reinstating needs no new approval. */
    public Grant suspend(CallerContext caller, String grantId, String reason) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        Grant suspended = grant.suspend(reason, clock.instant());
        changes.apply(grant, suspended, Actor.user(caller.subjectId()), "grant.suspended", "SUSPENDED", reason,
                Map.of("reason", reason));
        return suspended;
    }

    public Grant reinstate(CallerContext caller, String grantId) {
        Grant grant = require(caller, grantId);
        requireSteward(caller, grant.spaceIds());
        requireUsableAgent(caller.tenantId(), grant.agentId(), grant.purposes());
        Grant active = grant.reinstate(clock.instant());
        changes.apply(grant, active, Actor.user(caller.subjectId()), "grant.reinstated", "REINSTATED",
                "reinstated by " + caller.subjectId(), Map.of());
        return active;
    }

    @Transactional(readOnly = true)
    public Grant get(CallerContext caller, String grantId) {
        Grant grant = require(caller, grantId);
        if (!visible(caller, grant)) {
            throw notFound(grantId);
        }
        return grant;
    }

    /** Grants of one agent, or the tenant's grants in a status (the review queue), that the caller stewards. */
    @Transactional(readOnly = true)
    public List<Grant> list(CallerContext caller, @Nullable String agentId, @Nullable GrantStatus status,
            int limit) {
        List<Grant> found = agentId != null
                ? grants.findByAgent(caller.tenantId(), agentId).stream()
                        .filter(g -> status == null || g.status() == status).toList()
                : grants.list(caller.tenantId(), status, Math.clamp(limit, 1, MAX_LIST));
        return found.stream().filter(g -> visible(caller, g)).toList();
    }

    private boolean visible(CallerContext caller, Grant grant) {
        return grant.spaceIds().stream().anyMatch(s -> graph.isSteward(caller.subjectId(), s));
    }

    private Grant require(CallerContext caller, String grantId) {
        return grants.find(caller.tenantId(), grantId).orElseThrow(() -> notFound(grantId));
    }

    private void requireSteward(CallerContext caller, Collection<String> spaceIds) {
        for (String spaceId : spaceIds) {
            if (!graph.isSteward(caller.subjectId(), spaceId)) {
                throw new GrantException(Code.FORBIDDEN, "Steward role required on space " + spaceId);
            }
        }
    }

    private void requireUsableAgent(String tenantId, String agentId, Set<String> purposes) {
        Optional<RegisteredAgent> agent = agents.agent(tenantId, agentId);
        if (agent.isEmpty()) {
            if (requireRegisteredAgent) {
                throw new GrantException(Code.INVALID, "Agent " + agentId + " is not registered");
            }
            return;
        }
        if (!agent.get().isActive()) {
            throw new GrantException(Code.CONFLICT, "Agent " + agentId + " is " + agent.get().status());
        }
        if (!agent.get().declares(purposes)) {
            throw new GrantException(Code.INVALID, "Agent " + agentId + " does not declare purposes " + purposes);
        }
    }

    private static GrantException notFound(String grantId) {
        return new GrantException(Code.NOT_FOUND, "Grant " + grantId + " not found");
    }
}
