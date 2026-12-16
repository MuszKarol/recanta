package io.github.muszkarol.recanta.commons.events;

public interface DomainEventPublisher {

    void publish(String topic, EventEnvelope<?> event);
}
