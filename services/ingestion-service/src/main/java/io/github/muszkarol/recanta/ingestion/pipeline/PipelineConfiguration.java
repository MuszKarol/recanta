package io.github.muszkarol.recanta.ingestion.pipeline;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.micrometer.core.instrument.MeterRegistry;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.WorkerFactory;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Plain Temporal SDK wiring as in recall-service (ADR 0014); the worker runs with the application context. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "recanta.pipeline.temporal.enabled", havingValue = "true")
class PipelineConfiguration {

    @Bean(destroyMethod = "shutdown")
    WorkflowServiceStubs pipelineServiceStubs(PipelineProperties props) {
        return WorkflowServiceStubs.newServiceStubs(WorkflowServiceStubsOptions.newBuilder()
                .setTarget(props.temporal().target())
                .build());
    }

    @Bean
    WorkflowClient pipelineWorkflowClient(WorkflowServiceStubs stubs, PipelineProperties props) {
        return WorkflowClient.newInstance(stubs, WorkflowClientOptions.newBuilder()
                .setNamespace(props.temporal().namespace())
                .build());
    }

    @Bean
    PipelineTracker pipelineTracker(WorkflowClient client, PipelineProperties props) {
        return new TemporalPipelineTracker(client, props.temporal().taskQueue(), props);
    }

    @Bean
    PipelineEvents pipelineEvents(PipelineTracker tracker, PipelineStore store, Clock clock) {
        return new PipelineEvents(tracker, store, clock);
    }

    @Bean
    PipelineWorker pipelineWorker(WorkflowClient client, PipelineProperties props, PipelineStore store,
            AuditClient audit, MeterRegistry meters, Clock clock) {
        WorkerFactory factory = WorkerFactory.newInstance(client);
        PipelineWorker.register(factory, props.temporal().taskQueue(),
                new PipelineActivitiesImpl(store, audit, meters, clock));
        return new PipelineWorker(factory);
    }

    static final class PipelineWorker implements SmartLifecycle {

        private final WorkerFactory factory;
        private volatile boolean running;

        PipelineWorker(WorkerFactory factory) {
            this.factory = factory;
        }

        static void register(WorkerFactory factory, String taskQueue, PipelineActivities activities) {
            var worker = factory.newWorker(taskQueue);
            worker.registerWorkflowImplementationTypes(PipelineWorkflowImpl.class);
            worker.registerActivitiesImplementations(activities);
        }

        @Override
        public void start() {
            factory.start();
            running = true;
        }

        @Override
        public void stop() {
            factory.shutdown();
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }
    }
}
