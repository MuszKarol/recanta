package io.github.muszkarol.recanta.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DecisionTest {

    static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    static GrantView grant(String id, Set<String> spaces) {
        return new GrantView(id, "acme", "bot", spaces, Set.of("p"), 3, "MASKED", Set.of(), 5, NOW.plusSeconds(60),
                "ACTIVE", null, NOW);
    }

    @Test
    void keepsTheFirstDenialWhenNothingIsAllowed() {
        Decision decision = Decision.select(List.of("spc_1"), List.of(grant("g1", Set.of("spc_1")),
                grant("g2", Set.of("spc_1"))), Map.of("g1", PolicyVerdict.deny(DenialReason.MODEL_NOT_ALLOWED),
                        "g2", PolicyVerdict.deny(DenialReason.PURPOSE_NOT_ALLOWED)));

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.denialReason()).isEqualTo(DenialReason.MODEL_NOT_ALLOWED);
        assertThat(decision.maxLevel()).isEqualTo(-1);
    }

    @Test
    void aRevokedGrantDoesNotHideWhyTheLiveOneDenied() {
        Decision decision = Decision.select(List.of("spc_1"), List.of(grant("g1", Set.of("spc_1")),
                grant("g2", Set.of("spc_1"))), Map.of("g1", PolicyVerdict.deny(DenialReason.NO_GRANT),
                        "g2", PolicyVerdict.deny(DenialReason.PURPOSE_NOT_ALLOWED)));

        assertThat(decision.denialReason()).isEqualTo(DenialReason.PURPOSE_NOT_ALLOWED);
    }

    @Test
    void aGrantTheEngineDidNotAnswerForIsDenied() {
        Decision decision = Decision.select(List.of("spc_1"), List.of(grant("g1", Set.of("spc_1"))), Map.of());

        assertThat(decision.denialReason()).isEqualTo(DenialReason.NO_GRANT);
    }

    @Test
    void expiredGrantsAreNotActive() {
        assertThat(grant("g1", Set.of("spc_1")).isActive(NOW)).isTrue();
        assertThat(grant("g1", Set.of("spc_1")).isActive(NOW.plusSeconds(60))).isFalse();
    }
}
