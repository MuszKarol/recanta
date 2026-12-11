package io.github.muszkarol.recanta.grants.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrantTest {

    static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");
    static final Instant NEXT_YEAR = Instant.parse("2027-12-11T09:00:00Z");

    static Grant pending(int maxLevel) {
        return Grant.request("grt_1", "acme", "support-bot", Set.of("spc_1"), Set.of("customer-support"), maxLevel,
                Anonymization.PSEUDONYMIZED, Set.of(), 8, NEXT_YEAR, "steward-1", NOW);
    }

    static GrantException.Code code(Runnable action) {
        try {
            action.run();
        } catch (GrantException e) {
            return e.code();
        }
        throw new AssertionError("No GrantException");
    }

    @Test
    void confidentialGrantNeedsTwoApproversOtherThanTheRequester() {
        Grant grant = pending(2);

        assertThat(code(() -> grant.approve("steward-1", NOW))).isEqualTo(GrantException.Code.FORBIDDEN);
        Grant once = grant.approve("steward-2", NOW);
        assertThat(once.status()).isEqualTo(GrantStatus.PENDING);
        assertThat(code(() -> once.approve("steward-2", NOW))).isEqualTo(GrantException.Code.CONFLICT);
        assertThat(once.approve("owner-1", NOW).isActive(NOW)).isTrue();
        assertThat(pending(1).approve("steward-2", NOW).status()).isEqualTo(GrantStatus.ACTIVE);
    }

    @Test
    void renewalCopiesTheTermsAndStartsOver() {
        Grant active = pending(1).approve("steward-2", NOW);

        Grant renewal = active.renewal("grt_2", NEXT_YEAR.plusSeconds(3600), "steward-2", NOW);

        assertThat(renewal.status()).isEqualTo(GrantStatus.PENDING);
        assertThat(renewal.renewalOf()).isEqualTo("grt_1");
        assertThat(renewal.approvals()).isEmpty();
        assertThat(renewal.spaceIds()).isEqualTo(active.spaceIds());
        assertThat(code(() -> active.renewal("grt_3", NEXT_YEAR, "s", NOW))).isEqualTo(GrantException.Code.INVALID);
        assertThat(code(() -> pending(1).renewal("grt_3", NEXT_YEAR.plusSeconds(1), "s", NOW)))
                .isEqualTo(GrantException.Code.CONFLICT);
    }

    @Test
    void expiresOnlyAfterItsDate() {
        Grant active = pending(1).approve("steward-2", NOW);

        assertThat(code(() -> active.expire(NOW))).isEqualTo(GrantException.Code.CONFLICT);
        Grant expired = active.expire(NEXT_YEAR);
        assertThat(expired.status()).isEqualTo(GrantStatus.EXPIRED);
        assertThat(expired.holdsConsumerRelation()).isFalse();
        assertThat(code(() -> expired.revoke("late", NEXT_YEAR))).isEqualTo(GrantException.Code.CONFLICT);
    }

    @Test
    void consumerRelationLastsAsLongAsTheLongestGrantHoldingIt() {
        Grant shortGrant = pending(1).approve("steward-2", NOW);
        Grant longGrant = Grant.request("grt_2", "acme", "support-bot", Set.of("spc_1", "spc_2"),
                Set.of("customer-support"), 1, Anonymization.MASKED, Set.of(), 8, NEXT_YEAR.plusSeconds(60),
                "steward-1", NOW).approve("steward-2", NOW);

        assertThat(Grant.consumerExpiry(List.of(shortGrant, longGrant), "spc_1")).contains(NEXT_YEAR.plusSeconds(60));
        assertThat(Grant.consumerExpiry(List.of(shortGrant, longGrant.suspend("x", NOW)), "spc_1"))
                .contains(NEXT_YEAR.plusSeconds(60));
        assertThat(Grant.consumerExpiry(List.of(shortGrant, longGrant.revoke("ended", NOW)), "spc_1"))
                .contains(NEXT_YEAR);
        assertThat(Grant.consumerExpiry(List.of(shortGrant), "spc_2")).isEmpty();
    }

    @Test
    void agentMayOnlyBeGrantedPurposesItDeclares() {
        RegisteredAgent agent = RegisteredAgent.of("acme", "bot", "owner", List.of("support"), "ACTIVE", 1);

        assertThat(agent.declares(Set.of("support"))).isTrue();
        assertThat(agent.declares(Set.of("support", "marketing"))).isFalse();
        assertThat(RegisteredAgent.of("acme", "bot", "owner", List.of(), "ACTIVE", 1).declares(Set.of("any")))
                .isTrue();
    }
}
