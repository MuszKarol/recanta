package io.github.muszkarol.recanta.commons.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Deletes published outbox rows and inbox entries once they are no longer needed, in small batches so it never
 * holds many locks. Inbox entries must outlive the Kafka retention, or a replayed event would be handled twice.
 */
public class OutboxRetention {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRetention.class);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final Duration keepPublished;
    private final Duration keepInbox;
    private final int batchSize;

    public OutboxRetention(JdbcClient jdbc, Clock clock, Duration keepPublished, Duration keepInbox, int batchSize) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.keepPublished = keepPublished;
        this.keepInbox = keepInbox;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${recanta.outbox.retention.interval:1h}", initialDelayString = "5m")
    public void purge() {
        long outbox = drain("""
                DELETE FROM outbox_event WHERE id IN (
                    SELECT id FROM outbox_event WHERE published_at < :cutoff ORDER BY id LIMIT :limit)
                """, keepPublished);
        long inbox = drain("""
                DELETE FROM inbox_event WHERE ctid IN (
                    SELECT ctid FROM inbox_event WHERE processed_at < :cutoff LIMIT :limit)
                """, keepInbox);
        if (outbox + inbox > 0) {
            LOG.info("Purged {} published outbox rows and {} inbox entries", outbox, inbox);
        }
    }

    private long drain(String sql, Duration keep) {
        Timestamp cutoff = Timestamp.from(clock.instant().minus(keep));
        long total = 0;
        int deleted;
        do {
            deleted = jdbc.sql(sql).param("cutoff", cutoff).param("limit", batchSize).update();
            total += deleted;
        } while (deleted == batchSize && !Thread.currentThread().isInterrupted());
        return total;
    }
}
