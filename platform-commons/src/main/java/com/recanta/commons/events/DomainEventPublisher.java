package com.recanta.commons.events;

public interface DomainEventPublisher {

    void publish(String topic, EventEnvelope<?> event);
}
