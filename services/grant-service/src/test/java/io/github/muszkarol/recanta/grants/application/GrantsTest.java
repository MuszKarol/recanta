package io.github.muszkarol.recanta.grants.application;

import static io.github.muszkarol.recanta.grants.application.GrantFixture.NOW;
import static io.github.muszkarol.recanta.grants.application.GrantFixture.caller;
import static io.github.muszkarol.recanta.grants.application.GrantFixture.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.grants.application.port.in.GrantRequest;
import io.github.muszkarol.recanta.grants.domain.Anonymization;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantException;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrantsTest {

    final GrantFixture f = new GrantFixture();

    @Test
    void activationWritesTheRelationAndPublishesTheTerms() {
        Grant pending = f.grants.request(caller("steward-1"), request(Set.of("spc_docs"), 2, Duration.ofDays(90)));
        f.grants.approve(caller("steward-2"), pending.id());

        assertThat(f.events).isEmpty();
        assertThat(f.consumerExpiry("spc_docs")).isEmpty();

        Grant active = f.grants.approve(caller("owner-1"), pending.id());

        assertThat(active.status()).isEqualTo(GrantStatus.ACTIVE);
        assertThat(f.consumerExpiry("spc_docs")).contains(NOW.plus(Duration.ofDays(90)));
        GrantChanged event = f.lastChange();
        assertThat(event.change()).isEqualTo("APPROVED");
        assertThat(event.grant()).isNotNull();
        assertThat(event.grant().maxLevel()).isEqualTo(2);
        assertThat(event.grant().approvals()).containsExactly("steward-2", "owner-1");
        assertThat(f.audit).extracting(AuditEvent::action)
                .containsExactly("grant.requested", "grant.approved", "grant.approved");
    }

    @Test
    void onlyStewardsOfEveryCoveredSpaceManageAGrant() {
        GrantRequest both = request(Set.of("spc_docs", "spc_hr"), 1, Duration.ofDays(30));

        assertThatThrownBy(() -> f.grants.request(caller("steward-2"), both)).isInstanceOf(GrantException.class)
                .extracting(e -> ((GrantException) e).code()).isEqualTo(GrantException.Code.FORBIDDEN);
        Grant pending = f.grants.request(caller("steward-1"), both);
        assertThatThrownBy(() -> f.grants.approve(caller("steward-1"), pending.id()))
                .isInstanceOf(GrantException.class);
        assertThat(f.grants.list(caller("steward-2"), null, GrantStatus.PENDING, 50)).hasSize(1);
        assertThat(f.grants.list(caller("anna"), null, GrantStatus.PENDING, 50)).isEmpty();
        assertThatThrownBy(() -> f.grants.get(caller("anna"), pending.id())).isInstanceOf(GrantException.class)
                .extracting(e -> ((GrantException) e).code()).isEqualTo(GrantException.Code.NOT_FOUND);
    }

    @Test
    void theAgentMustBeRegisteredActiveAndDeclareThePurposes() {
        GrantRequest unknown = new GrantRequest("ghost-bot", Set.of("spc_docs"), Set.of("customer-support"), 1,
                Anonymization.MASKED, Set.of(), 8, NOW.plus(Duration.ofDays(1)));
        GrantRequest marketing = new GrantRequest("support-bot", Set.of("spc_docs"), Set.of("marketing"), 1,
                Anonymization.MASKED, Set.of(), 8, NOW.plus(Duration.ofDays(1)));

        assertThat(code(() -> f.grants.request(caller("steward-1"), unknown))).isEqualTo(GrantException.Code.INVALID);
        assertThat(code(() -> f.grants.request(caller("steward-1"), marketing)))
                .isEqualTo(GrantException.Code.INVALID);

        Grant pending = f.grants.request(caller("steward-1"), request(Set.of("spc_docs"), 1, Duration.ofDays(1)));
        f.store.saveIfNewer(RegisteredAgent.of("acme", "support-bot", "owner-1", List.of("customer-support"),
                RegisteredAgent.SUSPENDED, 2));
        assertThat(code(() -> f.grants.approve(caller("owner-1"), pending.id())))
                .isEqualTo(GrantException.Code.CONFLICT);
    }

    @Test
    void revokingOneOfTwoOverlappingGrantsKeepsTheOther() {
        Grant shorter = f.active(Set.of("spc_docs"), Duration.ofDays(30));
        Grant longer = f.active(Set.of("spc_docs", "spc_hr"), Duration.ofDays(90));

        assertThat(f.consumerExpiry("spc_docs")).contains(NOW.plus(Duration.ofDays(90)));

        f.grants.revoke(caller("steward-1"), longer.id(), "contract ended");

        assertThat(f.consumerExpiry("spc_docs")).contains(NOW.plus(Duration.ofDays(30)));
        assertThat(f.consumerExpiry("spc_hr")).isEmpty();

        f.grants.revoke(caller("steward-1"), shorter.id(), "contract ended");
        assertThat(f.consumerExpiry("spc_docs")).isEmpty();
    }

    @Test
    void suspensionKeepsTheRelationSoReinstatingNeedsNoApproval() {
        Grant active = f.active(Set.of("spc_docs"), Duration.ofDays(30));

        f.grants.suspend(caller("steward-2"), active.id(), "investigating");
        assertThat(f.consumerExpiry("spc_docs")).isPresent();
        assertThat(f.grants.reinstate(caller("steward-2"), active.id()).status()).isEqualTo(GrantStatus.ACTIVE);
        assertThat(f.changes()).containsExactly("APPROVED", "SUSPENDED", "REINSTATED");
    }

    @Test
    void approvedRenewalReplacesTheGrantItRenews() {
        Grant current = f.active(Set.of("spc_docs"), Duration.ofDays(30));

        Grant renewal = f.grants.renew(caller("steward-1"), current.id(), NOW.plus(Duration.ofDays(400)));

        assertThat(f.store.grants.get(current.id()).status()).isEqualTo(GrantStatus.ACTIVE);
        assertThat(f.consumerExpiry("spc_docs")).contains(NOW.plus(Duration.ofDays(30)));

        f.grants.approve(caller("owner-1"), renewal.id());

        assertThat(f.store.grants.get(current.id()).status()).isEqualTo(GrantStatus.REVOKED);
        assertThat(f.store.grants.get(current.id()).statusReason()).isEqualTo("renewed by " + renewal.id());
        assertThat(f.consumerExpiry("spc_docs")).contains(NOW.plus(Duration.ofDays(400)));
        assertThat(f.changes()).containsExactly("APPROVED", "APPROVED", "REVOKED");
    }

    private static GrantException.Code code(Runnable action) {
        try {
            action.run();
        } catch (GrantException e) {
            return e.code();
        }
        throw new AssertionError("No GrantException");
    }
}
