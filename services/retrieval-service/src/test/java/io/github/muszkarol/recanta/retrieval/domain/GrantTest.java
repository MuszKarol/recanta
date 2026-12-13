package io.github.muszkarol.recanta.retrieval.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrantTest {

    static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");
    static final Instant NEXT_YEAR = Instant.parse("2027-11-23T09:00:00Z");

    static Grant pending(int maxLevel) {
        return Grant.request("grt_1", "acme", "support-bot", Set.of("spc_1"), Set.of("customer-support"), maxLevel,
                Anonymization.PSEUDONYMIZED, Set.of(), 8, NEXT_YEAR, "steward-1", NOW);
    }

    @Test
    void internalGrantNeedsOneApproverOtherThanRequester() {
        Grant grant = pending(1);

        assertThatThrownBy(() -> grant.approve("steward-1", NOW)).isInstanceOf(GrantException.class)
                .extracting(e -> ((GrantException) e).code()).isEqualTo(GrantException.Code.FORBIDDEN);
        Grant active = grant.approve("steward-2", NOW);

        assertThat(active.status()).isEqualTo(GrantStatus.ACTIVE);
        assertThat(active.isActive(NOW)).isTrue();
        assertThat(active.isActive(NEXT_YEAR)).isFalse();
    }

    @Test
    void confidentialGrantNeedsTwoDistinctApprovers() {
        Grant once = pending(2).approve("steward-2", NOW);

        assertThat(once.status()).isEqualTo(GrantStatus.PENDING);
        assertThatThrownBy(() -> once.approve("steward-2", NOW)).isInstanceOf(GrantException.class);
        assertThat(once.approve("owner-1", NOW).status()).isEqualTo(GrantStatus.ACTIVE);
    }

    @Test
    void suspendAndReinstateKeepApprovals() {
        Grant active = pending(1).approve("steward-2", NOW);
        Grant suspended = active.suspend("missing revocation ACK", NOW);

        assertThat(suspended.isActive(NOW)).isFalse();
        assertThat(suspended.holdsConsumerRelation()).isTrue();
        assertThat(suspended.reinstate(NOW).isActive(NOW)).isTrue();
        assertThat(active.revoke("contract ended", NOW).holdsConsumerRelation()).isFalse();
    }

    @Test
    void rejectsInvalidRequests() {
        assertThatThrownBy(() -> Grant.request("grt_1", "acme", "bot", Set.of(), Set.of("p"), 1,
                Anonymization.MASKED, Set.of(), 8, NEXT_YEAR, "s", NOW)).isInstanceOf(GrantException.class);
        assertThatThrownBy(() -> Grant.request("grt_1", "acme", "bot", Set.of("spc_1"), Set.of("p"), 4,
                Anonymization.MASKED, Set.of(), 8, NEXT_YEAR, "s", NOW)).isInstanceOf(GrantException.class);
        assertThatThrownBy(() -> Grant.request("grt_1", "acme", "bot", Set.of("spc_1"), Set.of("p"), 1,
                Anonymization.MASKED, Set.of(), 8, NOW, "s", NOW)).isInstanceOf(GrantException.class);
    }

    @Test
    void consumerRelationLastsAsLongAsTheLongestGrantHoldingIt() {
        Grant shortGrant = pending(1).approve("steward-2", NOW);
        Grant longGrant = Grant.request("grt_2", "acme", "support-bot", Set.of("spc_1", "spc_2"),
                Set.of("customer-support"), 1, Anonymization.MASKED, Set.of(), 8, NEXT_YEAR.plusSeconds(60),
                "steward-1", NOW).approve("steward-2", NOW);

        assertThat(Grant.consumerExpiry(List.of(shortGrant, longGrant), "spc_1")).contains(NEXT_YEAR.plusSeconds(60));
        assertThat(Grant.consumerExpiry(List.of(shortGrant, longGrant.revoke("ended", NOW)), "spc_1"))
                .contains(NEXT_YEAR);
        assertThat(Grant.consumerExpiry(List.of(shortGrant), "spc_2")).isEmpty();
    }
}
