package io.github.muszkarol.recanta.retrieval.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.AccessScope.SpaceGrant;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort.DecisionUnavailableException;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort.RemoteDecision;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.ModelHosting;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RemoteAccessResolverTest {

    private static final ModelUse MODEL = new ModelUse("bielik-11b", ModelHosting.LOCAL);
    private static final SpaceGrant GRANT = new SpaceGrant(2, "grt_1", Anonymization.MASKED, 8);

    private final InMemoryRetrieval store = new InMemoryRetrieval();
    private RemoteDecision answer = new RemoteDecision(Map.of(), null);
    private boolean down;

    private String simulatedReason;

    private final RemoteAccessResolver resolver = new RemoteAccessResolver(new AccessDecisionPort() {
        @Override
        public RemoteDecision decide(CallerContext caller, ModelUse model, Collection<String> requested) {
            if (down) {
                throw new DecisionUnavailableException("down", null);
            }
            return answer;
        }

        @Override
        public RemoteDecision simulate(CallerContext subject, ModelUse model, String reason) {
            simulatedReason = reason;
            return decide(subject, model, List.of());
        }
    }, store);

    @Test
    void simulatesThroughTheServiceWithTheSameChecks() {
        answer = new RemoteDecision(Map.of("spc_hr", GRANT), null);

        AccessScope scope = resolver.simulate(caller(Set.of("knowledge:search")), "knowledge:search", MODEL,
                "remediation rem_1");

        assertThat(scope.spaces()).containsEntry("spc_hr", GRANT);
        assertThat(simulatedReason).isEqualTo("remediation rem_1");
        store.frozen.add("spc_hr");
        assertThatThrownBy(() -> resolver.simulate(caller(Set.of("knowledge:search")), "knowledge:search", MODEL,
                "remediation rem_1")).isInstanceOf(RetrievalDenied.class);
    }

    @Test
    void usesTheSpacesTheServiceAllows() {
        answer = new RemoteDecision(Map.of("spc_hr", GRANT), null);

        AccessScope scope = resolver.resolve(caller(Set.of("knowledge:search")), "knowledge:search", MODEL, List.of());

        assertThat(scope.spaces()).containsEntry("spc_hr", GRANT);
    }

    @Test
    void checksTheTokenScopeBeforeAsking() {
        down = true;

        assertDenied(caller(Set.of()), DenialReason.MISSING_SCOPE);
    }

    @Test
    void refusesWhenTheServiceDoesNotAnswer() {
        down = true;

        assertDenied(caller(Set.of("knowledge:search")), DenialReason.DECISION_UNAVAILABLE);
    }

    @Test
    void passesTheServiceDenialReasonOn() {
        answer = new RemoteDecision(Map.of(), "AGENT_BLOCKED");
        assertDenied(caller(Set.of("knowledge:search")), DenialReason.AGENT_BLOCKED);

        answer = new RemoteDecision(Map.of(), "SOMETHING_NEW");
        assertDenied(caller(Set.of("knowledge:search")), DenialReason.NO_GRANT);
    }

    @Test
    void dropsSpacesFrozenHereEvenWhenTheServiceAllowsThem() {
        answer = new RemoteDecision(Map.of("spc_hr", GRANT), null);
        store.frozen.add("spc_hr");

        assertDenied(caller(Set.of("knowledge:search")), DenialReason.SPACE_FROZEN);
    }

    private void assertDenied(CallerContext caller, DenialReason reason) {
        assertThatThrownBy(() -> resolver.resolve(caller, "knowledge:search", MODEL, List.of()))
                .isInstanceOf(RetrievalDenied.class)
                .extracting(e -> ((RetrievalDenied) e).reason()).isEqualTo(reason);
    }

    private static CallerContext caller(Set<String> scopes) {
        return new CallerContext("acme", "anna", "support-bot", "support-bot", "customer-support", "sid", "jti",
                scopes);
    }
}
