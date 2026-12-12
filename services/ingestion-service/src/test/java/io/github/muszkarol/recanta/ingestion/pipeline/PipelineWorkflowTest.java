package io.github.muszkarol.recanta.ingestion.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The workflow on Temporal's in-memory test server; time skipping covers the timeouts. */
class PipelineWorkflowTest {

    private static final String QUEUE = "document-pipeline";
    private static final Instant T0 = Instant.parse("2026-12-12T08:00:00Z");

    private TestWorkflowEnvironment env;
    private final InMemoryPipelineStore store = new InMemoryPipelineStore();
    private final List<AuditEvent> audit = new CopyOnWriteArrayList<>();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private TemporalPipelineTracker tracker;

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        Worker worker = env.newWorker(QUEUE);
        worker.registerWorkflowImplementationTypes(PipelineWorkflowImpl.class);
        worker.registerActivitiesImplementations(new PipelineActivitiesImpl(store, audit::add, meters,
                Clock.fixed(T0, ZoneOffset.UTC)));
        env.start();
        tracker = new TemporalPipelineTracker(env.getWorkflowClient(), QUEUE,
                new PipelineProperties(Duration.ofMinutes(30), Duration.ofHours(72), Duration.ofDays(30), null));
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void reach(String versionId, Stage stage) {
        tracker.reached("acme", "doc_1", versionId, new StageReached(stage, T0, stage.name().toLowerCase()));
    }

    private PipelineRun await(String versionId, Predicate<PipelineRun> condition) {
        long until = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < until) {
            var run = store.find("acme", versionId);
            if (run.isPresent() && condition.test(run.get())) {
                return run.get();
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("Condition not met for " + versionId + ": " + store.find("acme", versionId));
    }

    private WorkflowExecutionStatus status(String versionId) {
        var stub = env.getWorkflowClient().newUntypedWorkflowStub(TemporalPipelineTracker.workflowId(versionId));
        var execution = stub.getExecution();
        return env.getWorkflowClient().getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(
                DescribeWorkflowExecutionRequest.newBuilder().setNamespace(env.getNamespace())
                        .setExecution(execution).build())
                .getWorkflowExecutionInfo().getStatus();
    }

    @Test
    void followsAnAutomaticallyApprovedVersionToPublication() {
        for (Stage stage : List.of(Stage.UPLOADED, Stage.EXTRACTED, Stage.CLEANED, Stage.PII_PROCESSED,
                Stage.APPROVED, Stage.INDEXED, Stage.PUBLISHED)) {
            reach("ver_1", stage);
        }

        PipelineRun run = await("ver_1", r -> r.state() == RunState.PUBLISHED);

        assertThat(run.steps()).extracting(StageReached::stage).containsExactly(Stage.UPLOADED, Stage.EXTRACTED,
                Stage.CLEANED, Stage.PII_PROCESSED, Stage.APPROVED, Stage.INDEXED, Stage.PUBLISHED);
        WorkflowStub.fromTyped(env.getWorkflowClient().newWorkflowStub(PipelineWorkflow.class,
                TemporalPipelineTracker.workflowId("ver_1"))).getResult(Void.class);
        assertThat(status("ver_1")).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
        assertThat(audit).isEmpty();
    }

    @Test
    void reportsAStalledStepOnceAndRecoversWhenItCompletes() {
        reach("ver_2", Stage.UPLOADED);
        await("ver_2", r -> r.stage() == Stage.UPLOADED);

        env.sleep(Duration.ofMinutes(31));
        PipelineRun stalled = await("ver_2", r -> r.state() == RunState.STALLED);
        env.sleep(Duration.ofHours(2));

        assertThat(stalled.stalledSince()).isNotNull();
        assertThat(audit).extracting(AuditEvent::action).containsExactly("pipeline.stalled");
        assertThat(audit.getFirst().decision()).isEqualTo("UPLOADED");
        assertThat(meters.counter("recanta.pipeline.stalled", "stage", "UPLOADED").count()).isEqualTo(1);

        reach("ver_2", Stage.EXTRACTED);
        PipelineRun recovered = await("ver_2", r -> r.stage() == Stage.EXTRACTED);
        assertThat(recovered.state()).isEqualTo(RunState.RUNNING);
        assertThat(recovered.stalledSince()).isNull();
    }

    @Test
    void waitsLongerForAReviewDecisionThanForAService() {
        for (Stage stage : List.of(Stage.UPLOADED, Stage.EXTRACTED, Stage.CLEANED, Stage.PII_PROCESSED,
                Stage.IN_REVIEW)) {
            reach("ver_3", stage);
        }
        await("ver_3", r -> r.stage() == Stage.IN_REVIEW);

        env.sleep(Duration.ofHours(48));
        assertThat(store.find("acme", "ver_3").orElseThrow().state()).isEqualTo(RunState.RUNNING);

        env.sleep(Duration.ofHours(25));
        await("ver_3", r -> r.state() == RunState.STALLED);

        reach("ver_3", Stage.REJECTED);
        PipelineRun rejected = await("ver_3", r -> r.state() == RunState.REJECTED);
        assertThat(rejected.finishedAt()).isNotNull();
    }

    @Test
    void abandonsAVersionWithoutProgressAfterTheLimit() {
        reach("ver_4", Stage.UPLOADED);
        await("ver_4", r -> r.stage() == Stage.UPLOADED);

        env.sleep(Duration.ofDays(31));

        PipelineRun abandoned = await("ver_4", r -> r.state() == RunState.ABANDONED);
        assertThat(abandoned.stage()).isEqualTo(Stage.UPLOADED);
        assertThat(audit).extracting(AuditEvent::action).containsExactly("pipeline.stalled", "pipeline.abandoned");
    }

    @Test
    void keepsTheFurthestStageWhenEventsArriveOutOfOrderOrTwice() {
        reach("ver_5", Stage.EXTRACTED);
        reach("ver_5", Stage.UPLOADED);
        reach("ver_5", Stage.EXTRACTED);
        reach("ver_5", Stage.INDEXED);
        reach("ver_5", Stage.APPROVED);

        PipelineRun run = await("ver_5", r -> r.steps().size() == 4);

        assertThat(run.stage()).isEqualTo(Stage.INDEXED);
        assertThat(run.state()).isEqualTo(RunState.RUNNING);
    }

    @Test
    void anExtractionFailureEndsThePipelineAndLateEventsAreIgnored() {
        reach("ver_6", Stage.UPLOADED);
        tracker.reached("acme", "doc_1", "ver_6", new StageReached(Stage.FAILED, T0, "Extraction: ENCRYPTED"));

        PipelineRun failed = await("ver_6", r -> r.state() == RunState.FAILED);
        WorkflowStub.fromTyped(env.getWorkflowClient().newWorkflowStub(PipelineWorkflow.class,
                TemporalPipelineTracker.workflowId("ver_6"))).getResult(Void.class);
        reach("ver_6", Stage.EXTRACTED);

        assertThat(failed.steps()).extracting(StageReached::detail).contains("Extraction: ENCRYPTED");
        assertThat(store.find("acme", "ver_6").orElseThrow().steps()).hasSize(2);
    }
}
