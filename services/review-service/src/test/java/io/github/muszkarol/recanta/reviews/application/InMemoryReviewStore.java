package io.github.muszkarol.recanta.reviews.application;

import io.github.muszkarol.recanta.reviews.application.port.out.ReviewRepository;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewKind;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

class InMemoryReviewStore implements ReviewRepository {

    final Map<String, ReviewItem> items = new LinkedHashMap<>();

    @Override
    public void save(ReviewItem item) {
        items.put(item.id(), item);
    }

    @Override
    public Optional<ReviewItem> find(String tenantId, String reviewId) {
        return Optional.ofNullable(items.get(reviewId)).filter(i -> i.tenantId().equals(tenantId));
    }

    @Override
    public Optional<ReviewItem> lock(String tenantId, String reviewId) {
        return find(tenantId, reviewId);
    }

    @Override
    public Optional<ReviewItem> lockBySubject(String tenantId, ReviewKind kind, String subjectId) {
        return items.values().stream().filter(i -> i.tenantId().equals(tenantId) && i.kind() == kind
                && i.subjectId().equals(subjectId)).findFirst();
    }

    @Override
    public List<ReviewItem> list(String tenantId, @Nullable ReviewStatus status, int limit) {
        return items.values().stream().filter(i -> i.tenantId().equals(tenantId))
                .filter(i -> status == null || i.status() == status)
                .sorted(Comparator.comparing(ReviewItem::requestedAt).reversed()).limit(limit).toList();
    }

    @Override
    public List<ReviewItem> newlyOverdue(Instant now, int limit) {
        return items.values().stream().filter(i -> i.overdue(now) && i.overdueAt() == null).limit(limit).toList();
    }
}
