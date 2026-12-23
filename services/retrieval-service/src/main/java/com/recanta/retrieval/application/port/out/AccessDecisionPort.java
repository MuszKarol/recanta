package com.recanta.retrieval.application.port.out;

import com.recanta.commons.context.CallerContext;
import com.recanta.retrieval.application.AccessScope.SpaceGrant;
import com.recanta.retrieval.domain.ModelUse;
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
