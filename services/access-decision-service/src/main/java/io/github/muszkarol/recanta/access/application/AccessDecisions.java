package io.github.muszkarol.recanta.access.application;

import io.github.muszkarol.recanta.access.application.port.AccessState.PublishedDocument;
import io.github.muszkarol.recanta.access.application.port.AccessState;
import io.github.muszkarol.recanta.access.application.port.PolicyEngine;
import io.github.muszkarol.recanta.access.application.port.RelationGraph;
import io.github.muszkarol.recanta.access.domain.Decision;
import io.github.muszkarol.recanta.access.domain.DenialReason;
import io.github.muszkarol.recanta.access.domain.Explanation.GrantOutcome;
import io.github.muszkarol.recanta.access.domain.Explanation;
import io.github.muszkarol.recanta.access.domain.GrantView;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.PolicyVerdict;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Hot-path decisions: the spaces where the agent is {@code consumer} and the user it acts for is {@code viewer},
 * without frozen spaces, each up to the level the policy allows for the best grant covering it. An agent the
 * registry suspended or retired is denied at once, before its grants are suspended.
 */
public class AccessDecisions {

    public static final String DECIDE_SCOPE = "access:decide";
    /** For services that decide for someone other than the caller of the moment, as in answer remediation. */
    public static final String SIMULATE_SCOPE = "access:simulate";

    private final RelationGraph graph;
    private final AccessState state;
    private final PolicyEngine policy;
    private final SpaceCache cache;
    private final AuditClient audit;
    private final Clock clock;

    public AccessDecisions(RelationGraph graph, AccessState state, PolicyEngine policy, SpaceCache cache,
            AuditClient audit, Clock clock) {
        this.graph = graph;
        this.state = state;
        this.policy = policy;
        this.cache = cache;
        this.audit = audit;
        this.clock = clock;
    }

    /** The caller as retrieval-service saw it in the agent's token. */
    public record Subject(String tenantId, String subjectId, @Nullable String actorId, @Nullable String clientId,
            @Nullable String purpose) {

        public String agentId() {
            if (actorId != null) {
                return actorId;
            }
            return clientId != null ? clientId : subjectId;
        }

        public @Nullable String userId() {
            return actorId != null ? subjectId : null;
        }
    }

    public Decision decide(Subject subject, ModelUse model, Collection<String> requestedSpaces) {
        if (blocked(subject)) {
            return Decision.deny(DenialReason.AGENT_BLOCKED);
        }
        Set<String> candidates = new HashSet<>(allowedSpaces(subject));
        if (!requestedSpaces.isEmpty()) {
            candidates.retainAll(requestedSpaces);
        }
        if (candidates.isEmpty()) {
            return Decision.deny(DenialReason.NO_ACCESSIBLE_SPACE);
        }
        candidates.removeAll(state.frozenSpaces(subject.tenantId(), candidates));
        if (candidates.isEmpty()) {
            return Decision.deny(DenialReason.SPACE_FROZEN);
        }
        List<GrantView> grants = state.grants(subject.tenantId(), subject.agentId()).stream()
                .filter(g -> candidates.stream().anyMatch(g::covers)).toList();
        if (grants.isEmpty()) {
            return Decision.deny(DenialReason.NO_GRANT);
        }
        return Decision.select(candidates, grants, policy.evaluate(subject.purpose(), model, grants, clock.instant()));
    }

    /**
     * The decision the subject would get now, for a service that works on its behalf without its token, such as
     * answer remediation. Nothing is delivered to the subject, but every simulation is audited with its reason.
     */
    public Decision simulate(CallerContext service, Subject subject, ModelUse model,
            Collection<String> requestedSpaces, String reason) {
        if (!service.tenantId().equals(subject.tenantId())) {
            throw new AccessException(AccessException.Code.FORBIDDEN, "Simulation outside the caller's tenant");
        }
        Decision decision = decide(subject, model, requestedSpaces);
        Map<String, String> details = new LinkedHashMap<>();
        details.put("agent", subject.agentId());
        if (subject.userId() != null) {
            details.put("user", subject.userId());
        }
        details.put("reason", reason);
        details.put("spaces", String.join(",", decision.spaces().stream().map(s -> s.spaceId()).toList()));
        audit.record(new AuditEvent(clock.instant(), service.tenantId(), "SYSTEM", service.agentId(),
                "access.simulated", "agent", subject.agentId(), decision.allowed() ? "ALLOW" : "DENY", null,
                details));
        return decision;
    }

    /** For a person: stewards and auditors of the space may ask, and the question is audited. */
    public Explanation explainFor(CallerContext person, Subject subject, @Nullable String documentId,
            @Nullable String spaceId, ModelUse model) {
        Target target = target(subject.tenantId(), documentId, spaceId);
        if (!graph.mayInspect(person.subjectId(), target.spaceId())) {
            throw new AccessException(AccessException.Code.FORBIDDEN,
                    "Steward or auditor role required on space " + target.spaceId());
        }
        Explanation explanation = explain(subject, target, model);
        Map<String, String> details = new LinkedHashMap<>();
        details.put("agent", subject.agentId());
        details.put("space", target.spaceId());
        details.put("allowed", String.valueOf(explanation.allowed()));
        audit.record(new AuditEvent(clock.instant(), person.tenantId(), person.actorType(), person.subjectId(),
                "access.explained", documentId != null ? "document" : "space",
                documentId != null ? documentId : target.spaceId(), "OK", null, details));
        return explanation;
    }

    /** For a service with {@value #DECIDE_SCOPE}, such as an oversight job. */
    public Explanation explain(Subject subject, @Nullable String documentId, @Nullable String spaceId,
            ModelUse model) {
        return explain(subject, target(subject.tenantId(), documentId, spaceId), model);
    }

    private Explanation explain(Subject subject, Target target, ModelUse model) {
        String spaceId = target.spaceId();
        String agentId = subject.agentId();
        String userId = subject.userId();
        Instant now = clock.instant();
        List<String> path = new ArrayList<>();
        boolean consumer = graph.isConsumer(agentId, spaceId);
        path.add(consumer ? "agent:" + agentId + " consumer space:" + spaceId
                : "agent:" + agentId + " is not consumer of space:" + spaceId);
        boolean viewer = true;
        if (userId != null) {
            Optional<String> role = graph.viewerRole(userId, spaceId);
            viewer = role.isPresent();
            path.add(role.map(r -> "user:" + userId + " viewer space:" + spaceId + " as " + r)
                    .orElse("user:" + userId + " is not viewer of space:" + spaceId));
        }
        List<GrantView> grants = state.grants(subject.tenantId(), agentId).stream().filter(g -> g.covers(spaceId))
                .toList();
        Map<String, PolicyVerdict> verdicts = grants.isEmpty() ? Map.of()
                : policy.evaluate(subject.purpose(), model, grants, now);
        List<GrantOutcome> outcomes = grants.stream().map(g -> {
            PolicyVerdict v = verdicts.getOrDefault(g.id(), PolicyVerdict.deny(DenialReason.NO_GRANT));
            return new GrantOutcome(g.id(), g.status(), v.maxLevel(), v.reason());
        }).toList();

        DenialReason reason = null;
        if (blocked(subject)) {
            reason = DenialReason.AGENT_BLOCKED;
        } else if (!consumer || !viewer) {
            reason = DenialReason.NO_ACCESSIBLE_SPACE;
        } else if (!state.frozenSpaces(subject.tenantId(), List.of(spaceId)).isEmpty()) {
            reason = DenialReason.SPACE_FROZEN;
        }
        Decision decision = reason != null ? Decision.deny(reason)
                : Decision.select(List.of(spaceId), grants, verdicts);
        int maxLevel = decision.maxLevel();
        DenialReason denial = decision.denialReason();
        if (decision.allowed() && target.classification() > maxLevel) {
            denial = DenialReason.ABOVE_MAX_LEVEL;
        }
        String policyResult = decision.allowed()
                ? "max_level " + maxLevel + " from " + decision.spaces().getFirst().grantId() + " for "
                        + model.hosting() + " model"
                : "deny " + decision.denialReason();
        return new Explanation(denial == null, denial, spaceId, maxLevel, target.classification(), path, outcomes,
                policyResult);
    }

    private boolean blocked(Subject subject) {
        return state.agentStatus(subject.tenantId(), subject.agentId()).map(s -> !"ACTIVE".equals(s)).orElse(false);
    }

    private Set<String> allowedSpaces(Subject subject) {
        String agentId = subject.agentId();
        String userId = subject.userId();
        String key = subject.tenantId() + "|" + agentId + "|" + (userId == null ? "" : userId);
        return cache.get(key, () -> {
            Set<String> spaces = new HashSet<>(graph.consumerSpaces(agentId));
            if (userId != null) {
                spaces.retainAll(graph.viewerSpaces(userId));
            }
            return spaces;
        });
    }

    private Target target(String tenantId, @Nullable String documentId, @Nullable String spaceId) {
        if (documentId != null) {
            PublishedDocument document = state.document(tenantId, documentId).orElseThrow(() ->
                    new AccessException(AccessException.Code.NOT_FOUND, "Document " + documentId + " not found"));
            return new Target(document.spaceId(), document.classification());
        }
        if (spaceId == null || spaceId.isBlank()) {
            throw new AccessException(AccessException.Code.INVALID, "Name a document or a space");
        }
        return new Target(spaceId, -1);
    }

    private record Target(String spaceId, int classification) {}
}
