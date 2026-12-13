package io.github.muszkarol.recanta.access.application;

import static io.github.muszkarol.recanta.access.application.AccessFixture.NOW;
import static io.github.muszkarol.recanta.access.application.AccessFixture.forAnna;
import static io.github.muszkarol.recanta.access.application.AccessFixture.grant;
import static io.github.muszkarol.recanta.access.application.AccessFixture.local;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.access.application.AccessDecisions.Subject;
import io.github.muszkarol.recanta.access.application.port.AccessState.PublishedDocument;
import io.github.muszkarol.recanta.access.domain.Decision;
import io.github.muszkarol.recanta.access.domain.DenialReason;
import io.github.muszkarol.recanta.access.domain.Explanation;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.SpaceDecision;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import io.github.muszkarol.recanta.contracts.events.SpaceStatusChanged;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AccessDecisionsTest {

    final AccessFixture f = new AccessFixture();

    @Test
    void intersectsTheAgentAndTheUserAndPicksTheBestGrantPerSpace() {
        f.state.put(grant("grt_low", Set.of("spc_docs", "spc_hr"), 1, "MASKED"),
                grant("grt_high", Set.of("spc_docs"), 2, "PSEUDONYMIZED"),
                grant("grt_ops", Set.of("spc_ops"), 3, "MASKED"));

        Decision decision = f.decisions.decide(forAnna("customer-support"), local(), List.of());

        assertThat(decision.allowed()).isTrue();
        assertThat(decision.spaces()).containsExactly(
                new SpaceDecision("spc_docs", 2, "grt_high", "PSEUDONYMIZED", 8),
                new SpaceDecision("spc_hr", 1, "grt_low", "MASKED", 8));
        assertThat(decision.maxLevel()).isEqualTo(2);
        assertThat(f.policyCalls).isEqualTo(1);
    }

    @Test
    void externalModelsAreCappedAndRequestedSpacesNarrowTheResult() {
        f.state.put(grant("grt_high", Set.of("spc_docs", "spc_hr"), 3, "MASKED"));

        Decision decision = f.decisions.decide(forAnna("customer-support"), ModelUse.of("gpt", "external"),
                List.of("spc_hr"));

        assertThat(decision.spaces()).extracting(SpaceDecision::spaceId, SpaceDecision::maxLevel)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("spc_hr", 1));
    }

    @Test
    void deniesWithTheReason() {
        assertThat(f.decisions.decide(forAnna("customer-support"), local(), List.of()).denialReason())
                .isEqualTo(DenialReason.NO_GRANT);
        f.state.put(grant("grt_1", Set.of("spc_docs"), 1, "MASKED"));
        assertThat(f.decisions.decide(forAnna("marketing"), local(), List.of()).denialReason())
                .isEqualTo(DenialReason.PURPOSE_NOT_ALLOWED);
        assertThat(f.decisions.decide(forAnna("customer-support"), local(), List.of("spc_other")).denialReason())
                .isEqualTo(DenialReason.NO_ACCESSIBLE_SPACE);
        Subject bob = new Subject("acme", "bob", "support-bot", null, "customer-support");
        assertThat(f.decisions.decide(bob, local(), List.of()).denialReason())
                .as("bob is no viewer anywhere").isEqualTo(DenialReason.NO_ACCESSIBLE_SPACE);
    }

    @Test
    void killSwitchesTakeEffectOnTheNextRequest() {
        f.state.put(grant("grt_1", Set.of("spc_docs", "spc_hr"), 1, "MASKED"));

        f.projection.on(new SpaceStatusChanged("acme", "spc_docs", true, "leak", "stella", NOW));
        assertThat(f.decisions.decide(forAnna("customer-support"), local(), List.of()).spaces())
                .extracting(SpaceDecision::spaceId).containsExactly("spc_hr");
        f.projection.on(new SpaceStatusChanged("acme", "spc_hr", true, "leak", "stella", NOW));
        assertThat(f.decisions.decide(forAnna("customer-support"), local(), List.of()).denialReason())
                .isEqualTo(DenialReason.SPACE_FROZEN);

        f.projection.on(new SpaceStatusChanged("acme", "spc_hr", false, "fixed", "stella", NOW));
        f.projection.on(new AgentChanged("acme", "support-bot", "Bot", "owner", List.of(), "SUSPENDED", null, 3, NOW));
        assertThat(f.decisions.decide(forAnna("customer-support"), local(), List.of()).denialReason())
                .isEqualTo(DenialReason.AGENT_BLOCKED);
    }

    @Test
    void explainsWhyAnAgentSeesADocumentForAStewardOnly() {
        f.state.put(grant("grt_1", Set.of("spc_docs"), 2, "MASKED"));
        f.state.saveDocument(new PublishedDocument("acme", "doc_1", "spc_docs", "ver_1", 2, NOW));
        f.state.saveDocument(new PublishedDocument("acme", "doc_2", "spc_docs", "ver_2", 3, NOW));
        CallerContext stella = new CallerContext("acme", "stella", null, "console", null, null, null, Set.of());

        Explanation visible = f.decisions.explainFor(stella, forAnna("customer-support"), "doc_1", null, local());

        assertThat(visible.allowed()).isTrue();
        assertThat(visible.maxLevel()).isEqualTo(2);
        assertThat(visible.relationshipPath()).containsExactly("agent:support-bot consumer space:spc_docs",
                "user:anna viewer space:spc_docs as viewer");
        assertThat(visible.grants()).extracting(Explanation.GrantOutcome::grantId).containsExactly("grt_1");
        assertThat(f.audit).extracting(AuditEvent::action).containsExactly("access.explained");

        Explanation above = f.decisions.explainFor(stella, forAnna("customer-support"), "doc_2", null, local());
        assertThat(above.allowed()).isFalse();
        assertThat(above.denialReason()).isEqualTo(DenialReason.ABOVE_MAX_LEVEL);

        CallerContext anna = new CallerContext("acme", "anna", null, "console", null, null, null, Set.of());
        assertThatThrownBy(() -> f.decisions.explainFor(anna, forAnna("customer-support"), "doc_1", null, local()))
                .isInstanceOf(AccessException.class);
        assertThatThrownBy(() -> f.decisions.explain(forAnna("x"), "doc_404", null, local()))
                .isInstanceOf(AccessException.class);
    }

    @Test
    void simulationDecidesAsTheSubjectAndIsAudited() {
        f.state.put(grant("grt_high", Set.of("spc_docs"), 2, "MASKED"));
        var service = new CallerContext("acme", "service-account-retrieval-service", null, "retrieval-service",
                null, null, null, Set.of("access:simulate"));

        Decision decision = f.decisions.simulate(service, forAnna("customer-support"), local(), List.of(),
                "remediation rem_1");

        assertThat(decision.spaces()).extracting(SpaceDecision::spaceId).containsExactly("spc_docs");
        assertThat(f.audit).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("access.simulated");
            assertThat(e.actorId()).isEqualTo("retrieval-service");
            assertThat(e.decision()).isEqualTo("ALLOW");
            assertThat(e.attributes()).containsEntry("user", "anna").containsEntry("reason", "remediation rem_1");
        });
        var foreign = new CallerContext("globex", "svc", null, "retrieval-service", null, null, null, Set.of());
        assertThatThrownBy(() -> f.decisions.simulate(foreign, forAnna("customer-support"), local(), List.of(), "x"))
                .isInstanceOf(AccessException.class);
    }
}
