package io.github.muszkarol.recanta.commons.events;

/** Port for publishing integration events; services back it with a transactional outbox. */
public interface DomainEventPublisher {

    void publish(String topic, EventEnvelope<?> event);
}
