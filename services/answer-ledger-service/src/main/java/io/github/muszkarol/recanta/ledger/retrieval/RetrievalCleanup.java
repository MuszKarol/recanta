package io.github.muszkarol.recanta.ledger.retrieval;

import io.github.muszkarol.recanta.ledger.LedgerProperties;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class RetrievalCleanup {

    private static final Logger log = LoggerFactory.getLogger(RetrievalCleanup.class);

    private final RetrievalStore store;
    private final LedgerProperties properties;
    private final Clock clock;

    RetrievalCleanup(RetrievalStore store, LedgerProperties properties, Clock clock) {
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    void purge() {
        int removed = store.purgeBefore(clock.instant().minus(properties.retrievalRetention()));
        if (removed > 0) {
            log.info("Purged {} retrievals past retention", removed);
        }
    }
}
