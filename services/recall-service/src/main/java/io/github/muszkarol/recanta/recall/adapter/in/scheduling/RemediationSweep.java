package io.github.muszkarol.recanta.recall.adapter.in.scheduling;

import io.github.muszkarol.recanta.recall.application.RemediationCorrections;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends corrections to people notified after the remediation of their recall was approved. */
@Component
@ConditionalOnExpression("'${recanta.recall.remediation.steward-url:}' != ''")
class RemediationSweep {

    private static final int BATCH = 50;

    private final RemediationCorrections corrections;

    RemediationSweep(RemediationCorrections corrections) {
        this.corrections = corrections;
    }

    @Scheduled(fixedDelayString = "${recanta.recall.remediation.sweep-interval:PT1M}",
            initialDelayString = "${recanta.recall.remediation.sweep-interval:PT1M}")
    void sweep() {
        corrections.sweep(BATCH);
    }
}
