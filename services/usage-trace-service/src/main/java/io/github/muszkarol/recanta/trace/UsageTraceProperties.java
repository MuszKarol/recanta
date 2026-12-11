package io.github.muszkarol.recanta.trace;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("recanta.trace")
public record UsageTraceProperties(
        @Nullable Duration retention,
        @Nullable String anchorBucket,
        int maxQueryRows) {

    public UsageTraceProperties {
        retention = retention == null ? Duration.ofDays(730) : retention;
        anchorBucket = anchorBucket == null ? "recanta-trace-anchors" : anchorBucket;
        maxQueryRows = maxQueryRows <= 0 ? 1000 : maxQueryRows;
    }
}
