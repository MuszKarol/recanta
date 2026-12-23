package io.github.muszkarol.recanta.reviews.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.reviews.domain.ReviewException.Code;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReviewItemTest {

    static final Instant T0 = Instant.parse("2026-12-11T09:00:00Z");

    static ReviewRequest request(int approvals, Instant dueAt) {
        return new ReviewRequest("acme", ReviewKind.GRANT, "grt_1", "support-bot on HR", List.of("spc_b", "spc_a"),
                "steward-1", approvals, List.of(new ReviewerRole("STEWARD", "steward", null)), Map.of(), T0, dueAt);
    }

    static ReviewItem open(int approvals) {
        return ReviewItem.open("rev_1", request(approvals, T0.plus(Duration.ofDays(2))), T0);
    }

    @Test
    void keepsFourEyesAndOneDecisionPerReviewer() {
        ReviewItem item = open(2);

        assertThatThrownBy(() -> item.decide("steward-1", true, null, null, T0))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.FORBIDDEN));
        ReviewItem decided = item.decide("steward-2", true, "ok", null, T0);
        assertThat(decided.decisions()).singleElement()
                .satisfies(d -> assertThat(d.state()).isEqualTo(DecisionState.PENDING));
        assertThatThrownBy(() -> decided.decide("steward-2", false, "changed my mind", null, T0))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.CONFLICT));
        assertThat(item.spaceIds()).containsExactly("spc_a", "spc_b");
    }

    @Test
    void needsAReasonToRejectAndAClassificationOnlyOnDocuments() {
        ReviewItem item = open(1);

        assertThatThrownBy(() -> item.decide("steward-2", false, " ", null, T0))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.INVALID));
        assertThatThrownBy(() -> item.decide("steward-2", true, null, 2, T0))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.INVALID));
    }

    @Test
    void settlesDecisionsFromTheOwnersState() {
        ReviewItem item = open(2).decide("steward-2", true, null, null, T0).decide("owner-1", true, null, null, T0);

        ReviewItem partly = item.stateChanged(ReviewStatus.OPEN, List.of("steward-2"), null, "owner-1",
                "Not a space owner", T0);
        assertThat(partly.decisions()).extracting(ReviewDecision::state)
                .containsExactly(DecisionState.ACCEPTED, DecisionState.REFUSED);
        assertThat(partly.decisions().get(1).refusedReason()).isEqualTo("Not a space owner");
        // a refused reviewer may decide again
        ReviewItem again = partly.decide("owner-1", true, null, null, T0);
        assertThat(again.decisions()).hasSize(3);
    }

    @Test
    void refusesWhatIsStillPendingOnceClosed() {
        ReviewItem item = open(2).decide("steward-2", true, null, null, T0);

        ReviewItem withdrawn = item.stateChanged(ReviewStatus.WITHDRAWN, List.of(), null, null, null, T0);

        assertThat(withdrawn.decisions()).singleElement().satisfies(d -> {
            assertThat(d.state()).isEqualTo(DecisionState.REFUSED);
            assertThat(d.refusedReason()).isEqualTo("Review closed as WITHDRAWN");
        });
        assertThatThrownBy(() -> withdrawn.decide("steward-3", true, null, null, T0))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.CONFLICT));
    }

    @Test
    void staysAsItClosed() {
        ReviewItem rejected = open(1).decide("steward-2", false, "wrong scope", null, T0)
                .stateChanged(ReviewStatus.REJECTED, List.of(), "steward-2", null, null, T0);

        ReviewItem after = rejected.stateChanged(ReviewStatus.WITHDRAWN, List.of(), null, null, null,
                T0.plusSeconds(30));

        assertThat(after).isEqualTo(rejected);
    }

    @Test
    void startsANewRoundWhenAClosedItemIsRequestedAgain() {
        ReviewItem rejected = open(1).decide("steward-2", false, "too broad", null, T0)
                .stateChanged(ReviewStatus.REJECTED, List.of(), "steward-2", null, null, T0);
        ReviewItem stillOpen = open(2).decide("steward-2", true, null, null, T0);

        ReviewItem reopened = rejected.requestedAgain(request(1, T0.plus(Duration.ofDays(5))), T0.plusSeconds(60));
        ReviewItem refreshed = stillOpen.requestedAgain(request(1, T0.plus(Duration.ofDays(5))), T0.plusSeconds(60));

        assertThat(reopened.id()).isEqualTo("rev_1");
        assertThat(reopened.status()).isEqualTo(ReviewStatus.OPEN);
        assertThat(reopened.decisions()).isEmpty();
        assertThat(reopened.rejectedBy()).isNull();
        assertThat(refreshed.decisions()).hasSize(1);
        assertThat(refreshed.requiredApprovals()).isEqualTo(1);
    }

    @Test
    void isOverdueOnlyWhileOpen() {
        ReviewItem item = open(1);
        Instant late = T0.plus(Duration.ofDays(3));

        assertThat(item.overdue(T0)).isFalse();
        assertThat(item.overdue(late)).isTrue();
        assertThat(item.stateChanged(ReviewStatus.APPROVED, List.of("steward-2"), null, null, null, late)
                .overdue(late)).isFalse();
    }
}
