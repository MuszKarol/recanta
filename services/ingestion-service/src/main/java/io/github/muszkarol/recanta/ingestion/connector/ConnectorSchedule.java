package io.github.muszkarol.recanta.ingestion.connector;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "recanta.connectors.scheduler-enabled", matchIfMissing = true)
class ConnectorSchedule {

    private static final int BATCH = 5;

    private final ConnectorSync sync;

    ConnectorSchedule(ConnectorSync sync) {
        this.sync = sync;
    }

    @Scheduled(fixedDelayString = "${recanta.connectors.poll-interval:60s}", initialDelayString = "20s")
    void syncDue() {
        while (sync.runDue(BATCH) == BATCH) {
            // a full batch may leave more due sources behind
        }
    }
}
