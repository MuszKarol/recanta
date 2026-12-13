package io.github.muszkarol.recanta.grants.application;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.grants.application.port.in.GrantRequest;
import io.github.muszkarol.recanta.grants.application.port.out.AccessGraph;
import io.github.muszkarol.recanta.grants.domain.Anonymization;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Grant services wired to in-memory stores and the OpenFGA test double. */
class GrantFixture {

    static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    final MutableClock clock = new MutableClock(NOW);
    final InMemoryGrantStore store = new InMemoryGrantStore();
    final InMemoryRelations relations = new InMemoryRelations(clock);
    final List<EventEnvelope<?>> events = new ArrayList<>();
    final List<EventEnvelope<?>> reviewEvents = new ArrayList<>();
    final List<AuditEvent> audit = new ArrayList<>();
    final AccessGraph graph = new AccessGraph() {
        @Override
        public boolean isSteward(String userId, String spaceId) {
            return relations.check(RelationTuple.user(userId), "steward", RelationTuple.space(spaceId));
        }

        @Override
        public void setConsumer(String agentId, String spaceId, @Nullable Instant expiresAt) {
            relations.delete(List.of(RelationTuple.of(RelationTuple.agent(agentId), "consumer",
                    RelationTuple.space(spaceId))));
            if (expiresAt != null) {
                relations.write(List.of(new RelationTuple(RelationTuple.agent(agentId), "consumer",
                        RelationTuple.space(spaceId), expiresAt)));
            }
        }
    };
    final GrantReviews reviews = new GrantReviews((topic, e) -> reviewEvents.add(e), clock);
    final GrantChanges changes = new GrantChanges(store, graph, (topic, e) -> events.add(e), audit::add, reviews,
            clock);
    final Grants grants = new Grants(store, store, graph, changes, true, clock);
    final GrantAutomation automation = new GrantAutomation(store, store, changes, clock);
    final GrantReviewDecisions reviewDecisions = new GrantReviewDecisions(grants, store, reviews);

    GrantFixture() {
        relations.write(List.of(
                RelationTuple.of(RelationTuple.user("steward-1"), "steward", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("steward-2"), "steward", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("owner-1"), "owner", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("steward-1"), "steward", RelationTuple.space("spc_hr")),
                RelationTuple.of(RelationTuple.user("owner-1"), "owner", RelationTuple.space("spc_hr"))));
        store.saveIfNewer(RegisteredAgent.of("acme", "support-bot", "owner-1", List.of("customer-support"),
                RegisteredAgent.ACTIVE, 1));
    }

    static CallerContext caller(String subject) {
        return new CallerContext("acme", subject, null, "console", null, "sid", "jti", Set.of());
    }

    static GrantRequest request(Set<String> spaces, int level, Duration validity) {
        return new GrantRequest("support-bot", spaces, Set.of("customer-support"), level, Anonymization.MASKED,
                Set.of(), 8, NOW.plus(validity));
    }

    Grant active(Set<String> spaces, Duration validity) {
        Grant pending = grants.request(caller("steward-1"), request(spaces, 1, validity));
        return grants.approve(caller("owner-1"), pending.id());
    }

    Optional<Instant> consumerExpiry(String spaceId) {
        return relations.all().stream().filter(t -> t.user().equals("agent:support-bot")
                && t.relation().equals("consumer") && t.object().equals("space:" + spaceId))
                .map(RelationTuple::expiresAt).findFirst();
    }

    List<String> changes() {
        return events.stream().map(e -> ((GrantChanged) e.payload()).change()).toList();
    }

    GrantChanged lastChange() {
        return (GrantChanged) events.getLast().payload();
    }

    static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
