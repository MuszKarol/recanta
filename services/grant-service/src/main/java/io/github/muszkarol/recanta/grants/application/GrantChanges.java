package io.github.muszkarol.recanta.grants.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.grants.application.port.out.AccessGraph;
import io.github.muszkarol.recanta.grants.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/** Stores a grant change, brings the OpenFGA relation in line with it, publishes it and audits it. */
public class GrantChanges {

    public static final String SYSTEM = "grant-service";

    private final GrantRepository grants;
    private final AccessGraph graph;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final GrantReviews reviews;
    private final Clock clock;

    public GrantChanges(GrantRepository grants, AccessGraph graph, DomainEventPublisher events, AuditClient audit,
            GrantReviews reviews, Clock clock) {
        this.grants = grants;
        this.graph = graph;
        this.events = events;
        this.audit = audit;
        this.reviews = reviews;
        this.clock = clock;
    }

    /**
     * A change that does not yet touch access, such as a new request or a first of two approvals. Only the review
     * queue hears about it.
     */
    public void store(Grant grant, Actor actor, String action, Map<String, String> details) {
        grants.save(grant);
        if (grant.approvals().isEmpty()) {
            reviews.requested(grant);
        } else {
            reviews.stateChanged(grant, null, null, null);
        }
        record(grant, actor, action, details);
    }

    public void apply(Grant before, Grant after, Actor actor, String action, String change, String reason,
            Map<String, String> details) {
        apply(before, after, actor, action, change, reason, details, null);
    }

    /** @param rejectedBy the reviewer who rejected a pending grant, for the review queue */
    public void apply(Grant before, Grant after, Actor actor, String action, String change, String reason,
            Map<String, String> details, @Nullable String rejectedBy) {
        grants.save(after);
        if (before.holdsConsumerRelation() != after.holdsConsumerRelation()) {
            syncConsumer(after.tenantId(), after.agentId(), after.spaceIds());
        }
        Instant now = clock.instant();
        GrantChanged payload = new GrantChanged(after.tenantId(), after.id(), after.agentId(),
                after.spaceIds().stream().sorted().toList(), change, reason, now, snapshot(after));
        events.publish(Topics.GRANT_CHANGED, EventEnvelope.of("grant.changed", after.tenantId(), null, payload, now));
        if (before.status() == GrantStatus.PENDING) {
            reviews.stateChanged(after, rejectedBy, null, null);
        }
        record(after, actor, action, details);
    }

    public void syncConsumer(String tenantId, String agentId, Collection<String> spaceIds) {
        List<Grant> agentGrants = grants.findByAgent(tenantId, agentId);
        for (String spaceId : new TreeSet<>(spaceIds)) {
            graph.setConsumer(agentId, spaceId, Grant.consumerExpiry(agentGrants, spaceId).orElse(null));
        }
    }

    static GrantChanged.GrantSnapshot snapshot(Grant g) {
        return new GrantChanged.GrantSnapshot(g.purposes().stream().sorted().toList(), g.maxLevel(),
                g.anonymization().name(), g.allowedModels().stream().sorted().toList(), g.maxChunks(), g.expiresAt(),
                g.status().name(), g.requestedBy(), g.approvals(), g.statusReason(), g.createdAt(), g.updatedAt());
    }

    private void record(Grant grant, Actor actor, String action, Map<String, String> details) {
        audit.record(new AuditEvent(clock.instant(), grant.tenantId(), actor.type(), actor.id(), action, "grant",
                grant.id(), "OK", null, details));
    }

    /** Who made a change, as the audit log names it. */
    public record Actor(String type, String id) {

        public static Actor user(String subjectId) {
            return new Actor("USER", subjectId);
        }

        public static Actor system() {
            return new Actor("SYSTEM", SYSTEM);
        }
    }
}
