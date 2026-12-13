package io.github.muszkarol.recanta.retrieval.application.port.out;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.AccessScope.SpaceGrant;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import java.util.Collection;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** access-decision-service, which owns decisions once grants live in grant-service. */
public interface AccessDecisionPort {

    RemoteDecision decide(CallerContext caller, ModelUse model, Collection<String> requestedSpaces);

    /** The decision for {@code subject}, asked by this service on its behalf; audited with the reason. */
    RemoteDecision simulate(CallerContext subject, ModelUse model, String reason);

    record RemoteDecision(Map<String, SpaceGrant> spaces, @Nullable String denialReason) {

        public RemoteDecision {
            spaces = Map.copyOf(spaces);
        }
    }

    /** The service did not answer or answered with an error; the request fails closed. */
    class DecisionUnavailableException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public DecisionUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
