package io.github.muszkarol.recanta.ingestion.pipeline;

import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/** Thread safe: the Temporal test worker writes while the test thread reads. */
class InMemoryPipelineStore implements PipelineStore {

    private final Map<String, PipelineRun> runs = new ConcurrentHashMap<>();

    @Override
    public synchronized void record(String tenantId, String documentId, String versionId, StageReached step,
            Stage current, Instant now) {
        PipelineRun run = runs.get(versionId);
        if (run == null) {
            runs.put(versionId, new PipelineRun(versionId, tenantId, documentId, RunState.RUNNING, current, null,
                    step.at(), now, null, null, List.of(step)));
            return;
        }
        boolean moved = run.stage() != current;
        List<StageReached> steps = new ArrayList<>(run.steps());
        if (steps.stream().noneMatch(s -> s.stage() == step.stage())) {
            steps.add(step);
            steps.sort(Comparator.comparing(StageReached::at));
        }
        RunState state = moved && run.state() == RunState.STALLED ? RunState.RUNNING : run.state();
        runs.put(versionId, new PipelineRun(versionId, tenantId, documentId, state, current, run.reviewId(),
                run.startedAt().isBefore(step.at()) ? run.startedAt() : step.at(), now,
                moved ? null : run.stalledSince(), run.finishedAt(), steps));
    }

    @Override
    public synchronized void markStalled(String versionId, Stage stage, Instant since, Instant now) {
        PipelineRun r = runs.get(versionId);
        runs.put(versionId, new PipelineRun(r.versionId(), r.tenantId(), r.documentId(), RunState.STALLED, r.stage(),
                r.reviewId(), r.startedAt(), now, since, null, r.steps()));
    }

    @Override
    public synchronized void finish(String versionId, RunState state, Instant now) {
        PipelineRun r = runs.get(versionId);
        runs.put(versionId, new PipelineRun(r.versionId(), r.tenantId(), r.documentId(), state, r.stage(),
                r.reviewId(), r.startedAt(), now, null, now, r.steps()));
    }

    @Override
    public synchronized void linkReview(String tenantId, String documentId, String versionId, String reviewId,
            Instant now) {
        PipelineRun r = runs.get(versionId);
        runs.put(versionId, r == null
                ? new PipelineRun(versionId, tenantId, documentId, RunState.RUNNING, Stage.IN_REVIEW, reviewId, now,
                        now, null, null, List.of())
                : new PipelineRun(r.versionId(), r.tenantId(), r.documentId(), r.state(), r.stage(), reviewId,
                        r.startedAt(), r.updatedAt(), r.stalledSince(), r.finishedAt(), r.steps()));
    }

    @Override
    public Optional<String> versionOfReview(String reviewId) {
        return runs.values().stream().filter(r -> reviewId.equals(r.reviewId())).map(PipelineRun::versionId)
                .findFirst();
    }

    @Override
    public Optional<PipelineRun> find(String tenantId, String versionId) {
        return Optional.ofNullable(runs.get(versionId)).filter(r -> r.tenantId().equals(tenantId));
    }

    @Override
    public List<PipelineRun> list(String tenantId, @Nullable RunState state, Collection<String> spaceIds,
            int limit) {
        throw new UnsupportedOperationException("Runs carry no space here; JdbcPipelineStoreIT covers listing");
    }
}
