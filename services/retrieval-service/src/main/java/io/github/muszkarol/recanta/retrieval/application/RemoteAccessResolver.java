package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.AccessScope.SpaceGrant;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort.DecisionUnavailableException;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort.RemoteDecision;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort;
import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Asks access-decision-service and fails closed when it cannot answer. Frozen spaces are still removed here,
 * from this service's own copy of the kill-switch state, as a second line of defence.
 */
public class RemoteAccessResolver implements AccessScopes {

    private final AccessDecisionPort decisions;
    private final ContainmentStore containment;

    public RemoteAccessResolver(AccessDecisionPort decisions, ContainmentStore containment) {
        this.decisions = decisions;
        this.containment = containment;
    }

    @Override
    public AccessScope resolve(CallerContext caller, String requiredScope, ModelUse model,
            Collection<String> requestedSpaces) {
        return scope(caller, requiredScope, () -> decisions.decide(caller, model, requestedSpaces));
    }

    @Override
    public AccessScope simulate(CallerContext subject, String requiredScope, ModelUse model, String reason) {
        return scope(subject, requiredScope, () -> decisions.simulate(subject, model, reason));
    }

    private AccessScope scope(CallerContext caller, String requiredScope, Supplier<RemoteDecision> ask) {
        if (!caller.hasScope(requiredScope)) {
            throw new RetrievalDenied(DenialReason.MISSING_SCOPE, "Token lacks scope " + requiredScope);
        }
        RemoteDecision decision;
        try {
            decision = ask.get();
        } catch (DecisionUnavailableException e) {
            throw new RetrievalDenied(DenialReason.DECISION_UNAVAILABLE, "Access decision unavailable", e);
        }
        if (decision.spaces().isEmpty()) {
            throw new RetrievalDenied(reason(decision.denialReason()), "No active grant allows this request");
        }
        Map<String, SpaceGrant> allowed = new HashMap<>(decision.spaces());
        allowed.keySet().removeAll(containment.frozenSpaces(caller.tenantId(), allowed.keySet()));
        if (allowed.isEmpty()) {
            throw new RetrievalDenied(DenialReason.SPACE_FROZEN, "Requested spaces are frozen");
        }
        return new AccessScope(allowed);
    }

    private static DenialReason reason(@Nullable String code) {
        if (code == null) {
            return DenialReason.NO_GRANT;
        }
        try {
            return DenialReason.valueOf(code);
        } catch (IllegalArgumentException e) {
            return DenialReason.NO_GRANT;
        }
    }
}
