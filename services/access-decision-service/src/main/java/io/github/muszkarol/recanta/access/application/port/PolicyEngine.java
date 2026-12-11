package io.github.muszkarol.recanta.access.application.port;

import io.github.muszkarol.recanta.access.domain.GrantView;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.PolicyVerdict;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The contextual rule of {@code policy/recanta/retrieval.rego}, evaluated for every grant of a request at once. */
public interface PolicyEngine {

    /** Verdicts by grant id; a grant missing from the result is denied. */
    Map<String, PolicyVerdict> evaluate(@Nullable String purpose, ModelUse model, List<GrantView> grants,
            Instant now);

    /** Thrown when the policy cannot be evaluated; callers fail closed. */
    class PolicyUnavailableException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public PolicyUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
