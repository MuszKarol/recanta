package io.github.muszkarol.recanta.commons.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ships pending outbox rows to Kafka in order. Rows are locked with SKIP LOCKED so several replicas can run it.
 * A batch is sent at once and marked published up to the first failed send; the rest is sent again on the next
 * poll. Delivery is at-least-once; consumers deduplicate on the envelope's event id.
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
        } while (shipped != null && shipped == batchSize && !Thread.currentThread().isInterrupted());
    }

    int shipBatch() {
        List<Pending> batch = jdbc.sql("""
                SELECT id, topic, message_key, payload FROM outbox_event
                WHERE published_at IS NULL ORDER BY id LIMIT :limit FOR UPDATE SKIP LOCKED
                """)
                .param("limit", batchSize)
                .query(Pending.class)
                .list();
        int shipped = awaitSent(batch, send(batch));
        if (shipped > 0) {
            jdbc.sql("UPDATE outbox_event SET published_at = :now WHERE id IN (:ids)")
                    .param("now", Timestamp.from(clock.instant()))
                    .param("ids", batch.subList(0, shipped).stream().map(Pending::id).toList())
                    .update();
        }
        return shipped;
    }

    private List<CompletableFuture<?>> send(List<Pending> batch) {
        List<CompletableFuture<?>> sends = new ArrayList<>(batch.size());
        for (Pending p : batch) {
            try {
                sends.add(kafka.send(p.topic(), p.messageKey(), p.payload()));
            } catch (RuntimeException e) {
                sends.add(CompletableFuture.failedFuture(e));
                break;
            }
        }
        return sends;
    }

    private int awaitSent(List<Pending> batch, List<CompletableFuture<?>> sends) {
        long deadline = System.nanoTime() + sendTimeout.toNanos();
        for (int i = 0; i < sends.size(); i++) {
            try {
                sends.get(i).get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return i;
            } catch (ExecutionException | TimeoutException e) {
                Throwable cause = e instanceof ExecutionException ? e.getCause() : e;
                LOG.warn("Outbox relay stopped at row {} on topic {}: {}", batch.get(i).id(), batch.get(i).topic(),
                        cause.toString());
                return i;
            }
        }
        return sends.size();
    }
}
