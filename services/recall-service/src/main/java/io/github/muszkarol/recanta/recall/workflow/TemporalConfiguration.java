package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.recall.RecallProperties;
import io.github.muszkarol.recanta.recall.application.RecallSettings;
import io.github.muszkarol.recanta.recall.application.RecallSteps;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.WorkerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionOperations;

/** Plain Temporal SDK wiring; the worker starts after the application context and stops before it. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "recanta.recall.temporal.enabled", matchIfMissing = true)
public class TemporalConfiguration {

    @Bean(destroyMethod = "shutdown")
    WorkflowServiceStubs workflowServiceStubs(RecallProperties props) {
        return WorkflowServiceStubs.newServiceStubs(WorkflowServiceStubsOptions.newBuilder()
                .setTarget(props.temporal().target())
                .build());
    }

    @Bean
    WorkflowClient workflowClient(WorkflowServiceStubs stubs, RecallProperties props) {
        return WorkflowClient.newInstance(stubs, WorkflowClientOptions.newBuilder()
                .setNamespace(props.temporal().namespace())
                .build());
    }

    @Bean
    TemporalRecallWorkflows recallWorkflows(WorkflowClient client, RecallProperties props,
            RecallSettings settings) {
        return new TemporalRecallWorkflows(client, props.temporal().taskQueue(), settings.reminderAfter());
    }

    @Bean
    RecallWorker recallWorker(WorkflowClient client, RecallSteps steps, TransactionOperations tx,
            RecallProperties props) {
        WorkerFactory factory = WorkerFactory.newInstance(client);
        RecallWorker.register(factory, props.temporal().taskQueue(), new RecallActivitiesImpl(steps, tx));
        return new RecallWorker(factory);
    }

    static final class RecallWorker implements SmartLifecycle {

        private final WorkerFactory factory;
        private volatile boolean running;

        RecallWorker(WorkerFactory factory) {
            this.factory = factory;
        }

        static void register(WorkerFactory factory, String taskQueue, RecallActivities activities) {
            var worker = factory.newWorker(taskQueue);
            worker.registerWorkflowImplementationTypes(RecallWorkflowImpl.class);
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
