package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.AccessScope.SpaceGrant;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessGraph;
import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import io.github.muszkarol.recanta.retrieval.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.retrieval.domain.AccessPolicy;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import io.github.muszkarol.recanta.retrieval.domain.PolicyDecision;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Deny by default. A space is readable when the agent is its consumer, the user it acts for is its viewer,
 * an active grant covers it for the token's purpose and model, and the space is not frozen.
 */
public class AccessResolver implements AccessScopes {

    private final AccessGraph graph;
    private final GrantRepository grants;
    private final ContainmentStore containment;
    private final AllowedSpacesCache cache;
    private final Clock clock;

    public AccessResolver(AccessGraph graph, GrantRepository grants, ContainmentStore containment,
            AllowedSpacesCache cache, Clock clock) {
        this.graph = graph;
        this.grants = grants;
        this.containment = containment;
        this.cache = cache;
        this.clock = clock;
    }

    @Override
    public AccessScope resolve(CallerContext caller, String requiredScope, ModelUse model,
            Collection<String> requestedSpaces) {
        if (!caller.hasScope(requiredScope)) {
            throw new RetrievalDenied(DenialReason.MISSING_SCOPE, "Token lacks scope " + requiredScope);
        }
        Set<String> candidates = new HashSet<>(allowedSpaces(caller));
        if (!requestedSpaces.isEmpty()) {
            candidates.retainAll(requestedSpaces);
        }
        if (candidates.isEmpty()) {
            throw new RetrievalDenied(DenialReason.NO_ACCESSIBLE_SPACE, "No accessible space");
        }
        Set<String> frozen = containment.frozenSpaces(caller.tenantId(), candidates);
        candidates.removeAll(frozen);
        if (candidates.isEmpty()) {
            throw new RetrievalDenied(DenialReason.SPACE_FROZEN, "Requested spaces are frozen");
        }

        Instant now = clock.instant();
        List<Grant> agentGrants = grants.findByAgent(caller.tenantId(), caller.agentId());
        Map<String, SpaceGrant> allowed = new HashMap<>();
        DenialReason firstReason = DenialReason.NO_GRANT;
        boolean reasonSet = false;
        for (String spaceId : candidates) {
            SpaceGrant best = null;
            for (Grant grant : agentGrants) {
                if (!grant.covers(spaceId)) {
                    continue;
                }
                PolicyDecision decision = AccessPolicy.maxLevel(grant, caller.purpose(), model, now);
                if (decision.allowed()) {
                    if (best == null || decision.maxLevel() > best.maxLevel()) {
                        best = new SpaceGrant(decision.maxLevel(), grant.id(), grant.anonymization(),
                                grant.maxChunks());
                    }
                } else if (!reasonSet && decision.reason() != null) {
                    firstReason = decision.reason();
                    reasonSet = true;
                }
            }
            if (best != null) {
                allowed.put(spaceId, best);
            }
        }
        if (allowed.isEmpty()) {
            throw new RetrievalDenied(firstReason, "No active grant allows this request");
        }
        return new AccessScope(allowed);
    }

    private Set<String> allowedSpaces(CallerContext caller) {
        String agentId = caller.agentId();
        @Nullable String userId = caller.isDelegated() ? caller.subjectId() : null;
        String key = caller.tenantId() + "|" + agentId + "|" + (userId == null ? "" : userId);
        return cache.get(key, () -> {
            Set<String> spaces = new HashSet<>(graph.consumerSpaces(agentId));
            if (userId != null) {
                spaces.retainAll(graph.viewerSpaces(userId));
            }
            return spaces;
        });
    }
}
