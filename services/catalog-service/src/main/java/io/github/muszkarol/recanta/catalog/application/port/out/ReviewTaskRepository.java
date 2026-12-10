package io.github.muszkarol.recanta.catalog.application.port.out;

import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReviewTaskRepository {

    void save(ReviewTask task);

    Optional<ReviewTask> findTask(String tenantId, String taskId);

    List<ReviewTask> findOpen(String tenantId, Collection<String> spaceIds);
}
