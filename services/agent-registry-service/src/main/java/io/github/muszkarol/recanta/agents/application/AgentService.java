package io.github.muszkarol.recanta.agents.application;

import io.github.muszkarol.recanta.agents.domain.Agent;
import io.github.muszkarol.recanta.agents.domain.AgentException;
import io.github.muszkarol.recanta.agents.domain.AgentStatus;
import io.github.muszkarol.recanta.agents.domain.WebhookPolicy;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Registers agents and keeps their owners, purposes and webhook endpoints; every change is published. */
@Transactional
public class AgentService {

    public static final String READ_SCOPE = "agents:read";
    public static final String WRITE_SCOPE = "agents:write";

    public record Registration(String agentId, String name, @Nullable String ownerId, List<String> purposes,
            @Nullable String webhookUrl) {}

    public record Changes(String name, String ownerId, List<String> purposes, @Nullable String webhookUrl,
            @Nullable Long expectedVersion) {}

    private final AgentStore store;
    private final WebhookPolicy webhooks;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final Clock clock;

    public AgentService(AgentStore store, WebhookPolicy webhooks, DomainEventPublisher events, AuditClient audit,
            Clock clock) {
        this.store = store;
        this.webhooks = webhooks;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public Agent register(CallerContext caller, Registration r) {
        require(caller, WRITE_SCOPE);
        if (store.find(caller.tenantId(), r.agentId()).isPresent()) {
            throw new AgentException(AgentException.Code.CONFLICT, "Agent " + r.agentId() + " already exists");
        }
        String owner = r.ownerId() == null || r.ownerId().isBlank() ? caller.subjectId() : r.ownerId();
        Agent agent = Agent.register(caller.tenantId(), r.agentId(), r.name(), owner, r.purposes(),
                webhooks.check(r.webhookUrl()), clock.instant());
        store.insert(agent);
        changed(caller, agent, "agent.registered", Map.of());
        return agent;
    }

    public Agent update(CallerContext caller, String agentId, Changes c) {
        require(caller, WRITE_SCOPE);
        Agent current = load(caller, agentId);
        if (c.expectedVersion() != null && c.expectedVersion() != current.version()) {
            throw stale(agentId);
        }
        Agent next = current.update(c.name(), c.ownerId(), c.purposes(), webhooks.check(c.webhookUrl()),
                clock.instant());
        save(next);
        Map<String, String> details = new HashMap<>();
        if (!String.valueOf(current.webhookUrl()).equals(String.valueOf(next.webhookUrl()))) {
            details.put("webhookChanged", "true");
        }
        if (!current.ownerId().equals(next.ownerId())) {
            details.put("previousOwner", current.ownerId());
        }
        changed(caller, next, "agent.updated", details);
        return next;
    }

    public Agent changeStatus(CallerContext caller, String agentId, AgentStatus status, String reason) {
        require(caller, WRITE_SCOPE);
        if (reason == null || reason.isBlank()) {
            throw new AgentException(AgentException.Code.INVALID, "A reason is required");
        }
        Agent next = load(caller, agentId).withStatus(status, clock.instant());
        save(next);
        changed(caller, next, "agent." + status.name().toLowerCase(java.util.Locale.ROOT), Map.of("reason", reason));
        return next;
    }

    @Transactional(readOnly = true)
    public Agent get(CallerContext caller, String agentId) {
        if (!caller.scopes().contains(READ_SCOPE) && !agentId.equals(caller.agentId())) {
            throw forbidden(READ_SCOPE);
        }
        return load(caller, agentId);
    }

    @Transactional(readOnly = true)
    public List<Agent> list(CallerContext caller, @Nullable AgentStatus status, @Nullable String ownerId) {
        require(caller, READ_SCOPE);
        return store.list(caller.tenantId(), status, ownerId);
    }

    private Agent load(CallerContext caller, String agentId) {
        return store.find(caller.tenantId(), agentId).orElseThrow(() -> AgentException.notFound(agentId));
    }

    private void save(Agent agent) {
        if (!store.update(agent)) {
            throw stale(agent.agentId());
        }
    }

    private void changed(CallerContext caller, Agent agent, String action, Map<String, String> details) {
        var payload = new AgentChanged(agent.tenantId(), agent.agentId(), agent.name(), agent.ownerId(),
                agent.purposes(), agent.status().name(), agent.webhookUrl() == null ? null
                        : agent.webhookUrl().toString(), agent.version(), agent.updatedAt());
        events.publish(Topics.AGENT_CHANGED, EventEnvelope.of("AgentChanged", agent.tenantId(), null, payload,
                agent.updatedAt()));
        audit.record(new AuditEvent(agent.updatedAt(), agent.tenantId(), caller.isDelegated() ? "AGENT" : "USER",
                caller.subjectId(), action, "agent", agent.agentId(), null, null, details));
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.scopes().contains(scope)) {
            throw forbidden(scope);
        }
    }

    private static AgentException forbidden(String scope) {
        return new AgentException(AgentException.Code.FORBIDDEN, "Scope " + scope + " is required");
    }

    private static AgentException stale(String agentId) {
        return new AgentException(AgentException.Code.CONFLICT, "Agent " + agentId + " was changed concurrently");
    }
}
