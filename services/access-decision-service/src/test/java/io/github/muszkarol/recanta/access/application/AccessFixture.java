package io.github.muszkarol.recanta.access.application;

import io.github.muszkarol.recanta.access.application.port.AccessState;
import io.github.muszkarol.recanta.access.application.port.PolicyEngine;
import io.github.muszkarol.recanta.access.application.port.RelationGraph;
import io.github.muszkarol.recanta.access.domain.DenialReason;
import io.github.muszkarol.recanta.access.domain.GrantView;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.PolicyVerdict;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Decisions wired to in-memory state, the OpenFGA test double and a Java copy of the Rego rule. */
class AccessFixture {

    static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    final InMemoryRelations relations = new InMemoryRelations(clock);
    final InMemoryState state = new InMemoryState();
    final List<AuditEvent> audit = new ArrayList<>();
    int policyCalls;
    final PolicyEngine policy = (purpose, model, grants, now) -> {
        policyCalls++;
        Map<String, PolicyVerdict> verdicts = new HashMap<>();
        for (GrantView g : grants) {
            PolicyVerdict v;
            if (!g.isActive(now)) {
                v = PolicyVerdict.deny(DenialReason.NO_GRANT);
            } else if (purpose == null || !g.purposes().contains(purpose)) {
                v = PolicyVerdict.deny(DenialReason.PURPOSE_NOT_ALLOWED);
            } else if (!g.allowedModels().isEmpty() && !g.allowedModels().contains(model.name())) {
                v = PolicyVerdict.deny(DenialReason.MODEL_NOT_ALLOWED);
            } else {
                v = PolicyVerdict.allow(Math.min(g.maxLevel(), model.local() ? 3 : 1));
            }
            verdicts.put(g.id(), v);
        }
        return verdicts;
    };
    final RelationGraph graph = new RelationGraph() {
        @Override
        public Set<String> consumerSpaces(String agentId) {
            return relations.listObjects(RelationTuple.agent(agentId), "consumer", "space");
        }

        @Override
        public Set<String> viewerSpaces(String userId) {
            return relations.listObjects(RelationTuple.user(userId), "viewer", "space");
        }

        @Override
        public boolean isConsumer(String agentId, String spaceId) {
            return relations.check(RelationTuple.agent(agentId), "consumer", RelationTuple.space(spaceId));
        }

        @Override
        public Optional<String> viewerRole(String userId, String spaceId) {
            return List.of("owner", "steward", "editor", "viewer").stream().filter(r ->
                    relations.check(RelationTuple.user(userId), r, RelationTuple.space(spaceId))).findFirst();
        }

        @Override
        public boolean mayInspect(String userId, String spaceId) {
            return relations.check(RelationTuple.user(userId), "steward", RelationTuple.space(spaceId))
                    || relations.check(RelationTuple.user(userId), "auditor", RelationTuple.space(spaceId));
        }
    };
    final SpaceCache cache = new SpaceCache(Duration.ofSeconds(30), clock);
    final AccessDecisions decisions = new AccessDecisions(graph, state, policy, cache, audit::add, clock);
    final AccessProjection projection = new AccessProjection(state, cache);

    AccessFixture() {
        relations.write(List.of(
                RelationTuple.of(RelationTuple.user("anna"), "viewer", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("anna"), "editor", RelationTuple.space("spc_hr")),
                RelationTuple.of(RelationTuple.user("stella"), "steward", RelationTuple.space("spc_docs")),
                new RelationTuple(RelationTuple.agent("support-bot"), "consumer", RelationTuple.space("spc_docs"),
                        NOW.plus(Duration.ofDays(30))),
                new RelationTuple(RelationTuple.agent("support-bot"), "consumer", RelationTuple.space("spc_hr"),
                        NOW.plus(Duration.ofDays(30))),
                new RelationTuple(RelationTuple.agent("support-bot"), "consumer", RelationTuple.space("spc_ops"),
                        NOW.plus(Duration.ofDays(30)))));
    }

    static GrantView grant(String id, Set<String> spaces, int level, String anonymization) {
        return new GrantView(id, "acme", "support-bot", spaces, Set.of("customer-support"), level, anonymization,
                Set.of(), 8, NOW.plus(Duration.ofDays(30)), "ACTIVE", null, NOW);
    }

    static AccessDecisions.Subject forAnna(String purpose) {
        return new AccessDecisions.Subject("acme", "anna", "support-bot", "mcp-server", purpose);
    }

    static ModelUse local() {
        return ModelUse.of("bielik-11b", "local");
    }

    static final class InMemoryState implements AccessState {

        final Map<String, GrantView> grants = new LinkedHashMap<>();
        final Map<String, String> agents = new HashMap<>();
        final Map<String, String> frozen = new HashMap<>();
        final Map<String, PublishedDocument> documents = new HashMap<>();

        @Override
        public List<GrantView> grants(String tenantId, String agentId) {
            return grants.values().stream().filter(g -> g.tenantId().equals(tenantId) && g.agentId().equals(agentId))
                    .toList();
        }

        @Override
        public void saveGrant(GrantView grant) {
            GrantView known = grants.get(grant.id());
            if (known == null || !known.updatedAt().isAfter(grant.updatedAt())) {
                grants.put(grant.id(), grant);
            }
        }

        @Override
        public Optional<String> agentStatus(String tenantId, String agentId) {
            return Optional.ofNullable(agents.get(tenantId + "|" + agentId));
        }

        @Override
        public void saveAgent(String tenantId, String agentId, String status, long version) {
            agents.put(tenantId + "|" + agentId, status);
        }

        @Override
        public Set<String> frozenSpaces(String tenantId, Collection<String> spaceIds) {
            return spaceIds.stream().filter(s -> frozen.containsKey(tenantId + "|" + s)).collect(Collectors.toSet());
        }

        @Override
        public void setFrozen(String tenantId, String spaceId, boolean on, String reason, Instant at) {
            if (on) {
                frozen.put(tenantId + "|" + spaceId, reason);
            } else {
                frozen.remove(tenantId + "|" + spaceId);
            }
        }

        @Override
        public Optional<PublishedDocument> document(String tenantId, String documentId) {
            return Optional.ofNullable(documents.get(tenantId + "|" + documentId));
        }

        @Override
        public void saveDocument(PublishedDocument d) {
            documents.put(d.tenantId() + "|" + d.documentId(), d);
        }

        void put(GrantView... views) {
            for (GrantView v : views) {
                saveGrant(v);
            }
        }
    }
}
