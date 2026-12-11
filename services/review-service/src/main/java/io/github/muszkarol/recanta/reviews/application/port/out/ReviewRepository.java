package io.github.muszkarol.recanta.reviews.application.port.out;

import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewKind;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface ReviewRepository {

    void save(ReviewItem item);

    Optional<ReviewItem> find(String tenantId, String reviewId);

    /** Like {@link #find}, locked for the caller's transaction. */
    Optional<ReviewItem> lock(String tenantId, String reviewId);

    /** Locked for the caller's transaction. */
    Optional<ReviewItem> lockBySubject(String tenantId, ReviewKind kind, String subjectId);

    /** Newest first. */
    List<ReviewItem> list(String tenantId, @Nullable ReviewStatus status, int limit);

    /** Open items past their due time that were not marked overdue yet, locked for the caller's transaction. */
    List<ReviewItem> newlyOverdue(Instant now, int limit);
}
