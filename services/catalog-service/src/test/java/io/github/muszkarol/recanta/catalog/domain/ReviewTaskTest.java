package io.github.muszkarol.recanta.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReviewTaskTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    private static ReviewTask task(int required) {
        return new ReviewTask("rvw_1", "acme", "spc_1", "doc_1", "ver_1", "author", required, ReviewTask.Status.OPEN,
                List.of(), T0, T0.plusSeconds(3600));
    }

    private static ReviewDecision approve(String who) {
        return new ReviewDecision(who, true, null, T0);
    }

    @Test
    void restrictedNeedsTwoDistinctApprovers() {
        ReviewTask afterFirst = task(2).decide(approve("steward-1"));
        assertThat(afterFirst.status()).isEqualTo(ReviewTask.Status.OPEN);

        assertThatThrownBy(() -> afterFirst.decide(approve("steward-1"))).isInstanceOf(CatalogException.class);
        assertThat(afterFirst.decide(approve("owner-1")).status()).isEqualTo(ReviewTask.Status.APPROVED);
    }

    @Test
    void authorCannotReviewOwnVersion() {
        assertThatThrownBy(() -> task(1).decide(approve("author")))
                .isInstanceOf(CatalogException.class)
                .extracting(e -> ((CatalogException) e).code()).isEqualTo(CatalogException.Code.FORBIDDEN);
    }

    @Test
    void singleRejectionRejects() {
        ReviewTask rejected = task(2).decide(new ReviewDecision("steward-1", false, "contains PESEL", T0));

        assertThat(rejected.status()).isEqualTo(ReviewTask.Status.REJECTED);
    }

    @Test
    void policyAlwaysSendsConfidentialAndSuspiciousContentToHumans() {
        var lenient = new ReviewPolicy(false, Classification.INTERNAL);

        assertThat(lenient.needsHumanReview(Classification.INTERNAL, 0)).isFalse();
        assertThat(lenient.needsHumanReview(Classification.CONFIDENTIAL, 0)).isTrue();
        assertThat(lenient.needsHumanReview(Classification.PUBLIC, 1)).isTrue();
        assertThat(lenient.requiredApprovals(Classification.RESTRICTED)).isEqualTo(2);
    }
}
