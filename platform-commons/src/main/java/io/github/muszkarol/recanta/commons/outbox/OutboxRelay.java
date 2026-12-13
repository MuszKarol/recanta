package io.github.muszkarol.recanta.commons.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ships pending outbox rows to Kafka in order. Rows are locked with SKIP LOCKED so several replicas can run it.
 * Delivery is at-least-once; consumers deduplicate on the envelope's event id.
 */
public class OutboxRelay {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int batchSize;
    private final Duration sendTimeout;

    public OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate tx, Clock clock,
            int batchSize, Duration sendTimeout) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.tx = tx;
        this.clock = clock;
        this.batchSize = batchSize;
        this.sendTimeout = sendTimeout;
    }

    record Pending(long id, String topic, String messageKey, String payload) {}

    @Scheduled(fixedDelayString = "${recanta.outbox.poll-interval:500ms}")
    public void relay() {
        Integer shipped;
        do {
            shipped = tx.execute(status -> shipBatch());
        } while (shipped != null && shipped == batchSize);
    }

    int shipBatch() {
        List<Pending> batch = jdbc.sql("""
                SELECT id, topic, message_key, payload FROM outbox_event
                WHERE published_at IS NULL ORDER BY id LIMIT :limit FOR UPDATE SKIP LOCKED
                """)
                .param("limit", batchSize)
                .query(Pending.class)
                .list();
        for (Pending p : batch) {
            try {
                kafka.send(p.topic(), p.messageKey(), p.payload()).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while relaying outbox", e);
            } catch (Exception e) {
                LOG.warn("Outbox relay stopped at row {} on topic {}: {}", p.id(), p.topic(), e.getMessage());
                throw new IllegalStateException("Kafka send failed", e);
            }
            jdbc.sql("UPDATE outbox_event SET published_at = :now WHERE id = :id")
                    .param("now", Timestamp.from(clock.instant()))
                    .param("id", p.id())
                    .update();
        }
        return batch.size();
    }
}
