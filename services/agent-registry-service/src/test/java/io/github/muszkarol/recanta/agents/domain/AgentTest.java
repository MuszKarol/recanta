package io.github.muszkarol.recanta.agents.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AgentTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    static Agent bot() {
        return Agent.register("acme", "support-bot", "Support bot", "anna", List.of("support", "support", "faq"),
                null, T0);
    }

    @Test
    void registersActiveWithSortedDistinctPurposes() {
        Agent agent = bot();

        assertThat(agent.status()).isEqualTo(AgentStatus.ACTIVE);
        assertThat(agent.purposes()).containsExactly("faq", "support");
        assertThat(agent.version()).isEqualTo(1);
    }

    @Test
    void rejectsIdsThatCannotBeKeycloakClients() {
        assertThatThrownBy(() -> Agent.register("acme", "Support Bot", "x", "anna", List.of(), null, T0))
                .isInstanceOfSatisfying(AgentException.class,
                        e -> assertThat(e.code()).isEqualTo(AgentException.Code.INVALID));
    }

    @Test
    void retiredAgentsStayRetired() {
        Agent retired = bot().withStatus(AgentStatus.RETIRED, T0.plusSeconds(60));

        assertThat(retired.version()).isEqualTo(2);
        assertThatThrownBy(() -> retired.withStatus(AgentStatus.ACTIVE, T0)).isInstanceOf(AgentException.class);
        assertThatThrownBy(() -> retired.update("x", "anna", List.of(), URI.create("https://a.example"), T0))
                .isInstanceOf(AgentException.class);
    }

    @Test
    void sameStatusIsAConflict() {
        assertThatThrownBy(() -> bot().withStatus(AgentStatus.ACTIVE, T0))
                .isInstanceOfSatisfying(AgentException.class,
                        e -> assertThat(e.code()).isEqualTo(AgentException.Code.CONFLICT));
    }
}
