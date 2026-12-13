package io.github.muszkarol.recanta.revocations.adapter.messaging;

import io.github.muszkarol.recanta.revocations.application.WebhookDispatcher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "recanta.revocations.dispatch-enabled", matchIfMissing = true)
class DispatchSchedule {

    private final WebhookDispatcher dispatcher;

    DispatchSchedule(WebhookDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /** Drains due deliveries; a full batch means more may be waiting, so it loops until a short batch. */
    @Scheduled(fixedDelayString = "${recanta.revocations.poll-interval:5s}")
    void dispatch() {
        int batch = dispatcher.batchSize();
        while (dispatcher.dispatchDue() == batch) {
            Thread.onSpinWait();
        }
    }
}
