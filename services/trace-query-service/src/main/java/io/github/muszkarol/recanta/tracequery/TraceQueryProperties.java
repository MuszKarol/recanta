package io.github.muszkarol.recanta.tracequery;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param source        the trace database written by usage-trace-service, opened read-only
 * @param maxRows       cap on rows returned by one lookup
 * @param maxStatsRange longest period one statistics query may cover
 * @param topEntries    agents and documents listed in statistics
 */
@ConfigurationProperties("recanta.trace-query")
public record TraceQueryProperties(
        Source source,
        int maxRows,
        @Nullable Duration maxStatsRange,
        int topEntries) {

    public record Source(String url, @Nullable String username, @Nullable String password, int poolSize) {

        public Source {
            poolSize = poolSize <= 0 ? 5 : poolSize;
        }
    }

    public TraceQueryProperties {
        maxRows = maxRows <= 0 ? 1000 : maxRows;
        maxStatsRange = maxStatsRange == null ? Duration.ofDays(92) : maxStatsRange;
        topEntries = topEntries <= 0 ? 20 : topEntries;
    }
}
