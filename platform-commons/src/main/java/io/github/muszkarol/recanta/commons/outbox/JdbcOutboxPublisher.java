package io.github.muszkarol.recanta.commons.outbox;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes events into the outbox table inside the caller's transaction; {@link OutboxRelay} ships them. */
public class JdbcOutboxPublisher implements DomainEventPublisher {

    private final JdbcClient jdbc;
    private final EventCodec codec;

    public JdbcOutboxPublisher(JdbcClient jdbc, EventCodec codec) {
        this.jdbc = jdbc;
        this.codec = codec;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String topic, EventEnvelope<?> event) {
        jdbc.sql("""
                INSERT INTO outbox_event (event_id, topic, message_key, payload, created_at)
                VALUES (:eventId, :topic, :key, :payload, :createdAt)
                """)
                .param("eventId", event.eventId())
                .param("topic", topic)
                .param("key", event.tenantId())
                .param("payload", codec.encode(event))
                .param("createdAt", java.sql.Timestamp.from(event.occurredAt()))
                .update();
    }
}
