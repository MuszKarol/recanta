package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Daily anchors: the head hash of every tenant chain goes to a bucket with Object Lock, so rewriting the trace
 * would also need rewriting immutable objects. Also removes rows past the retention period.
 */
public class ChainMaintenance {

    private static final Logger log = LoggerFactory.getLogger(ChainMaintenance.class);

    private final TraceStore store;
    private final ObjectStorage storage;
    private final String bucket;
    private final Duration retention;
    private final Clock clock;

    public ChainMaintenance(TraceStore store, ObjectStorage storage, String bucket, Duration retention, Clock clock) {
        this.store = store;
        this.storage = storage;
        this.bucket = bucket;
        this.retention = retention;
        this.clock = clock;
    }

    @Scheduled(cron = "${recanta.trace.anchor-cron:0 5 0 * * *}", zone = "UTC")
    public void anchor() {
        LocalDate day = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        for (ChainHead head : store.heads()) {
            String json = """
                    {"tenantId":"%s","seq":%d,"hash":"%s","headUpdatedAt":"%s","anchoredAt":"%s"}
                    """.formatted(head.tenantId(), head.lastSeq(), head.lastHash(), head.updatedAt(), clock.instant())
                    .strip();
            storage.put(bucket, head.tenantId() + "/" + day + ".json", json.getBytes(StandardCharsets.UTF_8),
                    "application/json");
        }
    }

    @Scheduled(cron = "${recanta.trace.retention-cron:0 30 1 * * *}", zone = "UTC")
    public void applyRetention() {
        Instant cutoff = clock.instant().minus(retention);
        int removed = store.deleteOlderThan(cutoff);
        if (removed > 0) {
            log.info("Removed {} trace rows older than {}", removed, cutoff);
        }
    }
}
