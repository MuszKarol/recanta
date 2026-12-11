package io.github.muszkarol.recanta.grants.application;

import static io.github.muszkarol.recanta.grants.application.GrantFixture.NOW;
import static io.github.muszkarol.recanta.grants.application.GrantFixture.caller;
import static io.github.muszkarol.recanta.grants.application.GrantFixture.request;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrantReviewsTest {

    final GrantFixture f = new GrantFixture();

    Grant pendingConfidential() {
        return f.grants.request(caller("steward-1"), request(Set.of("spc_docs"), 2, Duration.ofDays(30)));
    }

    ReviewDecisionMade decision(String grantId, String reviewer, boolean approve) {
        return new ReviewDecisionMade("acme", "rev_1", ReviewKind.GRANT, grantId, reviewer, approve,
                approve ? null : "too broad", null, List.of(), NOW);
    }

    ReviewStateChanged lastState() {
        return (ReviewStateChanged) f.reviewEvents.getLast().payload();
    }

    @Test
    void asksForAReviewWithTheGrantsPolicy() {
        Grant grant = pendingConfidential();

        ReviewRequested requested = (ReviewRequested) f.reviewEvents.getFirst().payload();
        assertThat(requested.kind()).isEqualTo(ReviewKind.GRANT);
        assertThat(requested.subjectId()).isEqualTo(grant.id());
        assertThat(requested.submittedBy()).isEqualTo("steward-1");
        assertThat(requested.requiredApprovals()).isEqualTo(2);
        assertThat(requested.eligibleReviewers()).containsExactly(GrantReviews.STEWARD);
        assertThat(requested.details()).containsEntry("agentId", "support-bot").containsEntry("maxLevel", "2");
    }

    @Test
    void appliesApprovalsFromTheQueueAndReportsEachStep() {
        Grant grant = pendingConfidential();

        f.reviewDecisions.onDecision(decision(grant.id(), "steward-2", true));
        assertThat(lastState().status()).isEqualTo(ReviewStatus.OPEN);
        assertThat(lastState().approvedBy()).containsExactly("steward-2");

        f.reviewDecisions.onDecision(decision(grant.id(), "owner-1", true));
        assertThat(lastState().status()).isEqualTo(ReviewStatus.APPROVED);
        assertThat(f.store.find("acme", grant.id()).orElseThrow().status()).isEqualTo(GrantStatus.ACTIVE);
    }

    @Test
    void reportsADecisionItsRulesRefuse() {
        Grant grant = f.grants.request(caller("steward-1"), request(Set.of("spc_docs", "spc_hr"), 1,
                Duration.ofDays(30)));

        // steward-2 does not steward spc_hr
        f.reviewDecisions.onDecision(decision(grant.id(), "steward-2", true));

        assertThat(lastState().status()).isEqualTo(ReviewStatus.OPEN);
        assertThat(lastState().refusedReviewerId()).isEqualTo("steward-2");
        assertThat(lastState().refusedReason()).isEqualTo("Steward role required on space spc_hr");
        assertThat(f.store.find("acme", grant.id()).orElseThrow().status()).isEqualTo(GrantStatus.PENDING);
    }

    @Test
    void tellsARejectionFromAWithdrawal() {
        Grant rejected = pendingConfidential();
        Grant withdrawn = pendingConfidential();

        f.reviewDecisions.onDecision(decision(rejected.id(), "steward-2", false));
        assertThat(lastState().status()).isEqualTo(ReviewStatus.REJECTED);
        assertThat(lastState().rejectedBy()).isEqualTo("steward-2");
        assertThat(f.store.find("acme", rejected.id()).orElseThrow().statusReason())
                .isEqualTo("rejected by steward-2: too broad");

        f.grants.revoke(caller("steward-1"), withdrawn.id(), "no longer needed");
        assertThat(lastState().status()).isEqualTo(ReviewStatus.WITHDRAWN);
        assertThat(lastState().subjectId()).isEqualTo(withdrawn.id());
    }

    @Test
    void saysNothingToTheQueueOnceAGrantLeftReview() {
        Grant active = f.active(Set.of("spc_docs"), Duration.ofDays(30));
        int before = f.reviewEvents.size();

        f.grants.suspend(caller("steward-1"), active.id(), "incident");

        assertThat(f.reviewEvents).hasSize(before);
    }
}
