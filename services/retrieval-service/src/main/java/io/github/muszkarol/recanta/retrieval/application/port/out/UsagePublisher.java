package io.github.muszkarol.recanta.retrieval.application.port.out;

import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;

public interface UsagePublisher {

    /**
     * @param failClosed wait for the broker acknowledgement and throw {@link UsageNotRecordedException} on failure
     */
    void publish(KnowledgeUsageEvent event, boolean failClosed);
}
