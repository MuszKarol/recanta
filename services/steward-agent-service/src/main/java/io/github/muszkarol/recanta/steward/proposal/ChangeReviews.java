package io.github.muszkarol.recanta.steward.proposal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ChangeReviews {

    Optional<ChangeReview> find(String tenantId, String versionId);

    void save(ChangeReview review);

    /** Moves a PROPOSED review to the reviewer's outcome; false when the recall is not a proposal or was decided. */
    boolean decide(String tenantId, String recallId, Outcome outcome, Instant at);

    List<ChangeReview> recent(String tenantId, int limit);

    Map<Outcome, Long> countByOutcome(String tenantId);
}
