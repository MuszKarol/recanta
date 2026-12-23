package com.recanta.catalog.application.port.out;

import com.recanta.catalog.domain.ReviewTask;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReviewTaskRepository {

    void save(ReviewTask task);

    Optional<ReviewTask> findTask(String tenantId, String taskId);

    List<ReviewTask> findOpen(String tenantId, Collection<String> spaceIds);
}
