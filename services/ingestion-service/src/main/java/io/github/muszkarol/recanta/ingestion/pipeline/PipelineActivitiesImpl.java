package io.github.muszkarol.recanta.ingestion.pipeline;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.tenancy.TenantScope;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

public class PipelineActivitiesImpl implements PipelineActivities {

    private static final String ACTOR = "document-pipeline";

    private final PipelineStore store;
    private final AuditClient audit;
    private final MeterRegistry meters;
    private final Clock clock;

    public PipelineActivitiesImpl(PipelineStore store, AuditClient audit, MeterRegistry meters, Clock clock) {
        this.store = store;
        this.audit = audit;
        this.meters = meters;
        this.clock = clock;
    }

    @Override
    public void record(PipelineStart start, StageReached event, Stage current) {
        try (var _ = TenantScope.bind(start.tenantId())) {
            store.record(start.tenantId(), start.documentId(), start.versionId(), event, current, clock.instant());
        }
    }

    @Override
    public void stalled(PipelineStart start, Stage stage, Instant since) {
        try (var _ = TenantScope.bind(start.tenantId())) {
            Instant now = clock.instant();
            store.markStalled(start.versionId(), stage, since, now);
            meters.counter("recanta.pipeline.stalled", "stage", stage.name()).increment();
            audit.record(new AuditEvent(now, start.tenantId(), "SYSTEM", ACTOR, "pipeline.stalled", "version",
                    start.versionId(), stage.name(), null, Map.of("document", start.documentId(),
                            "waitingMinutes", String.valueOf(Duration.between(since, now).toMinutes()))));
        }
    }

    @Override
    public void finished(PipelineStart start, Stage stage) {
        try (var _ = TenantScope.bind(start.tenantId())) {
            store.finish(start.versionId(), switch (stage) {
                case PUBLISHED -> RunState.PUBLISHED;
                case REJECTED -> RunState.REJECTED;
                default -> RunState.FAILED;
            }, clock.instant());
        }
    }

    @Override
    public void abandoned(PipelineStart start, Stage stage, Instant since) {
        try (var _ = TenantScope.bind(start.tenantId())) {
            Instant now = clock.instant();
            store.finish(start.versionId(), RunState.ABANDONED, now);
            audit.record(new AuditEvent(now, start.tenantId(), "SYSTEM", ACTOR, "pipeline.abandoned", "version",
                    start.versionId(), stage.name(), null, Map.of("document", start.documentId(),
                            "since", since.toString())));
        }
    }
}
