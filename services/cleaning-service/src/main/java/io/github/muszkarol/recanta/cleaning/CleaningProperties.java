package io.github.muszkarol.recanta.cleaning;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param nearDuplicateDistance highest SimHash Hamming distance (of 64 bits) still reported as a near duplicate;
 *                              the band index finds every match up to 3
 */
@ConfigurationProperties("recanta.cleaning")
public record CleaningProperties(@Nullable String cleanBucket, int nearDuplicateDistance) {

    public CleaningProperties {
        cleanBucket = cleanBucket == null ? "recanta-clean" : cleanBucket;
        nearDuplicateDistance = nearDuplicateDistance <= 0 ? 3 : Math.min(nearDuplicateDistance, 3);
    }
}
