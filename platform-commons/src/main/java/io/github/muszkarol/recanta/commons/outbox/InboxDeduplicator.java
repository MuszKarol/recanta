package io.github.muszkarol.recanta.commons.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Makes Kafka consumers idempotent: an event is handled once per consumer, inside the handler's transaction. */
public class InboxDeduplicator {

    private final JdbcClient jdbc;
    private final Clock clock;

    public InboxDeduplicator(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstDelivery(String consumer, String eventId) {
        int inserted = jdbc.sql("""
                INSERT INTO inbox_event (consumer, event_id, processed_at) VALUES (:consumer, :eventId, :at)
                ON CONFLICT DO NOTHING
                """)
                .param("consumer", consumer)
                .param("eventId", eventId)
                .param("at", Timestamp.from(clock.instant()))
                .update();
        return inserted == 1;
    }
}
