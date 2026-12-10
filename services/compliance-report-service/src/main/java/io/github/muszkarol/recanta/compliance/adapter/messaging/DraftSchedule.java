package io.github.muszkarol.recanta.compliance.adapter.messaging;

import io.github.muszkarol.recanta.compliance.application.Drafter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "recanta.compliance.drafting-enabled", matchIfMissing = true)
class DraftSchedule {

    private final Drafter drafter;

    DraftSchedule(Drafter drafter) {
        this.drafter = drafter;
    }

    /** A full batch means more may be waiting, so it loops until a short batch. */
    @Scheduled(fixedDelayString = "${recanta.compliance.poll-interval:10s}")
    void draft() {
        int batch = drafter.batchSize();
        while (drafter.draftDue() == batch) {
            Thread.onSpinWait();
        }
    }
}
