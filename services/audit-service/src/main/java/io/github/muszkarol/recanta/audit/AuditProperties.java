package io.github.muszkarol.recanta.audit;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param maxBatch entries per anchored object */
@ConfigurationProperties("recanta.audit")
public record AuditProperties(@Nullable String anchorBucket, int maxQueryRows, int maxBatch) {

    public AuditProperties {
        anchorBucket = anchorBucket == null ? "recanta-audit-archive" : anchorBucket;
        maxQueryRows = maxQueryRows <= 0 ? 500 : maxQueryRows;
        maxBatch = maxBatch <= 0 ? 50_000 : maxBatch;
    }
}
