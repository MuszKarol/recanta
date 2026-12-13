package io.github.muszkarol.recanta.grants.adapter.schedule;

import io.github.muszkarol.recanta.grants.GrantProperties;
import io.github.muszkarol.recanta.grants.application.GrantAutomation;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ExpirySchedule {

    private final GrantAutomation automation;
    private final GrantProperties properties;

    ExpirySchedule(GrantAutomation automation, GrantProperties properties) {
        this.automation = automation;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${recanta.grants.expiry-interval:60s}", initialDelayString = "10s")
    void expire() {
        while (automation.expireDue(properties.expiryBatch()) == properties.expiryBatch()) {
            // a full batch may leave more behind
        }
    }
}
