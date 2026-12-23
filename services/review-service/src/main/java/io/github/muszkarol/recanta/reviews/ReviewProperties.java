package io.github.muszkarol.recanta.reviews;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param overdueInterval how often open items past their due time are marked
 * @param maxPage         the most items one list request returns
 */
@ConfigurationProperties("recanta.reviews")
public record ReviewProperties(@Nullable Duration overdueInterval, int overdueBatch, int maxPage) {

    public ReviewProperties {
        overdueInterval = overdueInterval == null ? Duration.ofMinutes(5) : overdueInterval;
        overdueBatch = overdueBatch <= 0 ? 200 : overdueBatch;
        maxPage = maxPage <= 0 ? 200 : maxPage;
    }
}
