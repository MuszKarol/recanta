package io.github.muszkarol.recanta.catalog.domain;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What cleaning-service found about a version's text.
 *
 * @param duplicateOf another document's version with the same or nearly the same text
 */
public record VersionCleaning(
        String tenantId,
        String versionId,
        int qualityScore,
        List<String> qualityIssues,
        @Nullable String duplicateOf,
        boolean exactDuplicate,
        Instant cleanedAt) {

    public VersionCleaning {
        qualityIssues = qualityIssues == null ? List.of() : List.copyOf(qualityIssues);
    }

    /** A person must look at text that may be unreadable or that repeats another document. */
    public boolean needsHumanReview(int minQuality) {
        return qualityScore < minQuality || duplicateOf != null;
    }
}
