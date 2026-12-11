package io.github.muszkarol.recanta.grants.application;

import static io.github.muszkarol.recanta.grants.application.GrantFixture.NOW;
import static io.github.muszkarol.recanta.grants.application.GrantFixture.caller;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationOverdue;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrantAutomationTest {

    final GrantFixture f = new GrantFixture();

    static AgentChanged agent(String status, long version) {
        return new AgentChanged("acme", "support-bot", "Support bot", "owner-1", List.of("customer-support"), status,
                null, version, NOW);
    }

    GrantStatus status(Grant grant) {
        return f.store.grants.get(grant.id()).status();
    }

    @Test
    void anAcknowledgementLiftsOnlyTheSuspensionOfItsRevocation() {
        Grant grant = f.active(Set.of("spc_docs"), Duration.ofDays(30));

        f.automation.onRevocationOverdue(new RevocationOverdue("acme", "rev_1", "rcl_1", "support-bot", NOW, NOW));
        assertThat(status(grant)).isEqualTo(GrantStatus.SUSPENDED);

        f.automation.onRevocationAcked(new RevocationAcked("acme", "rev_other", "support-bot", 2, NOW));
        assertThat(status(grant)).isEqualTo(GrantStatus.SUSPENDED);

        f.automation.onRevocationAcked(new RevocationAcked("acme", "rev_1", "support-bot", 2, NOW));
        assertThat(status(grant)).isEqualTo(GrantStatus.ACTIVE);
        assertThat(f.audit).filteredOn(a -> a.actorType().equals("SYSTEM")).extracting(AuditEvent::action)
                .containsExactly("grant.suspended", "grant.reinstated");
    }

    @Test
    void grantsFollowTheAgentInTheRegistry() {
        Grant mine = f.active(Set.of("spc_docs"), Duration.ofDays(30));
        Grant stewards = f.active(Set.of("spc_hr"), Duration.ofDays(30));
        f.grants.suspend(caller("steward-1"), stewards.id(), "under review");

        f.automation.onAgentChanged(agent("SUSPENDED", 2));
        assertThat(status(mine)).isEqualTo(GrantStatus.SUSPENDED);

        f.automation.onAgentChanged(agent("ACTIVE", 1));
        assertThat(status(mine)).as("an older version is ignored").isEqualTo(GrantStatus.SUSPENDED);

        f.automation.onAgentChanged(agent("ACTIVE", 3));
        assertThat(status(mine)).isEqualTo(GrantStatus.ACTIVE);
        assertThat(status(stewards)).as("a steward's suspension stays").isEqualTo(GrantStatus.SUSPENDED);

        f.automation.onAgentChanged(agent("RETIRED", 4));
        assertThat(status(mine)).isEqualTo(GrantStatus.REVOKED);
        assertThat(status(stewards)).isEqualTo(GrantStatus.REVOKED);
        assertThat(f.consumerExpiry("spc_docs")).isEmpty();
        assertThat(f.consumerExpiry("spc_hr")).isEmpty();
    }

    @Test
    void expiredGrantsLoseTheirRelation() {
        Grant shortGrant = f.active(Set.of("spc_docs"), Duration.ofDays(1));
        Grant pending = f.grants.request(caller("steward-1"),
                GrantFixture.request(Set.of("spc_hr"), 1, Duration.ofDays(1)));
        Grant longGrant = f.active(Set.of("spc_hr"), Duration.ofDays(60));

        assertThat(f.automation.expireDue(10)).isZero();
        f.clock.advance(Duration.ofDays(2));

        assertThat(f.automation.expireDue(10)).isEqualTo(2);
        assertThat(status(shortGrant)).isEqualTo(GrantStatus.EXPIRED);
        assertThat(status(pending)).isEqualTo(GrantStatus.EXPIRED);
        assertThat(status(longGrant)).isEqualTo(GrantStatus.ACTIVE);
        assertThat(f.consumerExpiry("spc_docs")).isEmpty();
        assertThat(f.consumerExpiry("spc_hr")).isPresent();
        assertThat(f.lastChange().change()).isEqualTo("EXPIRED");
    }
}
