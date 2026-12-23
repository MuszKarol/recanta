package io.github.muszkarol.recanta.recall.domain;

import io.github.muszkarol.recanta.contracts.model.RecallType;

/**
 * Default actions of a recall type.
 *
 * @param contain      block the knowledge in catalog, index and retrieval
 * @param freezeSpaces also freeze the affected spaces (kill switch)
 * @param notifyFrom   lowest exposure level of people who get a notification
 * @param breachClock  run the GDPR Art. 33 clock when the reach contains personal data
 */
public record RecallPlan(boolean contain, boolean freezeSpaces, ExposureLevel notifyFrom, boolean breachClock) {

    public static RecallPlan of(RecallType type) {
        return switch (type) {
            case ERROR, POISONED -> new RecallPlan(true, false, ExposureLevel.DELIVERED, false);
            case OUTDATED -> new RecallPlan(false, false, ExposureLevel.CITED, false);
            case LEAK -> new RecallPlan(true, true, ExposureLevel.DELIVERED, true);
            case UNAUTHORIZED -> new RecallPlan(true, false, ExposureLevel.DELIVERED, false);
        };
    }
}
