package io.github.muszkarol.recanta.grants.application;

import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationOverdue;
import io.github.muszkarol.recanta.grants.application.GrantChanges.Actor;
import io.github.muszkarol.recanta.grants.application.port.out.AgentDirectory;
import io.github.muszkarol.recanta.grants.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import io.github.muszkarol.recanta.grants.domain.SuspensionReasons;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes the system makes on its own: recall escalation, the agent's state in the registry and expiry.
 * Each lifts only the suspensions it caused, so a steward's own suspension stays.
 */
@Transactional
public class GrantAutomation {

    private final GrantRepository grants;
    private final AgentDirectory agents;
    private final GrantChanges changes;
    private final Clock clock;

    public GrantAutomation(GrantRepository grants, AgentDirectory agents, GrantChanges changes, Clock clock) {
        this.grants = grants;
        this.agents = agents;
        this.changes = changes;
        this.clock = clock;
    }

    /** An agent that misses a revocation deadline loses access until it acknowledges. */
    public void onRevocationOverdue(RevocationOverdue e) {
        String reason = SuspensionReasons.revocationOverdue(e.revocationId());
        Instant now = clock.instant();
        for (Grant grant : grants.findByAgent(e.tenantId(), e.agentId())) {
            if (grant.isActive(now)) {
                changes.apply(grant, grant.suspend(reason, now), Actor.system(), "grant.suspended", "SUSPENDED",
                        reason, Map.of("revocationId", e.revocationId(), "recallId", e.recallId()));
            }
        }
    }

    public void onRevocationAcked(RevocationAcked e) {
        reinstate(e.tenantId(), e.agentId(), SuspensionReasons.revocationOverdue(e.revocationId()),
                "revocation " + e.revocationId() + " acknowledged", Map.of("revocationId", e.revocationId()));
    }

    public void onAgentChanged(AgentChanged e) {
        RegisteredAgent agent = RegisteredAgent.of(e.tenantId(), e.agentId(), e.ownerId(), e.purposes(), e.status(),
                e.version());
        if (!agents.saveIfNewer(agent)) {
            return;
        }
        Instant now = clock.instant();
        Map<String, String> details = Map.of("agentVersion", String.valueOf(e.version()));
        switch (e.status()) {
            case RegisteredAgent.SUSPENDED -> {
                for (Grant grant : grants.findByAgent(e.tenantId(), e.agentId())) {
                    if (grant.status() == GrantStatus.ACTIVE) {
                        changes.apply(grant, grant.suspend(SuspensionReasons.AGENT_SUSPENDED, now), Actor.system(),
                                "grant.suspended", "SUSPENDED", SuspensionReasons.AGENT_SUSPENDED, details);
                    }
                }
            }
            case RegisteredAgent.RETIRED -> {
                for (Grant grant : grants.findByAgent(e.tenantId(), e.agentId())) {
                    if (!grant.status().isFinal()) {
                        changes.apply(grant, grant.revoke("agent retired", now), Actor.system(), "grant.revoked",
                                "REVOKED", "agent retired", details);
                    }
                }
            }
            case RegisteredAgent.ACTIVE -> reinstate(e.tenantId(), e.agentId(), SuspensionReasons.AGENT_SUSPENDED,
                    "agent active again", details);
            default -> { }
        }
    }

    /** Ends grants past their expiry; OpenFGA's condition already denies them, this removes the tuples. */
    public int expireDue(int limit) {
        Instant now = clock.instant();
        int count = 0;
        for (Grant grant : grants.expired(now, limit)) {
            changes.apply(grant, grant.expire(now), Actor.system(), "grant.expired", "EXPIRED",
                    "expired at " + grant.expiresAt(), Map.of());
            count++;
        }
        return count;
    }

    private void reinstate(String tenantId, String agentId, String reason, String note, Map<String, String> details) {
        Instant now = clock.instant();
        for (Grant grant : grants.findByAgent(tenantId, agentId)) {
            if (grant.suspendedFor(reason) && grant.expiresAt().isAfter(now)) {
                changes.apply(grant, grant.reinstate(now), Actor.system(), "grant.reinstated", "REINSTATED", note,
                        details);
            }
        }
    }
}
