package io.github.muszkarol.recanta.notifications.adapter.messaging;

import io.github.muszkarol.recanta.notifications.application.Dispatcher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "recanta.notifications.dispatch-enabled", matchIfMissing = true)
class DispatchSchedule {

    private final Dispatcher dispatcher;

    DispatchSchedule(Dispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /** A full batch means more may be waiting, so it loops until a short batch. */
    @Scheduled(fixedDelayString = "${recanta.notifications.poll-interval:5s}")
    void dispatch() {
        int batch = dispatcher.batchSize();
        while (dispatcher.dispatchDue() == batch) {
            Thread.onSpinWait();
        }
    }
}
