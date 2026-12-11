package io.github.muszkarol.recanta.cleaning.clean;

import java.net.URI;
import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Outcome of cleaning one version; also the fingerprint later versions are compared with.
 *
 * @param simHash null when the text is too short to compare
 */
public record CleanedVersion(
        String tenantId,
        String versionId,
        String documentId,
        String spaceId,
        URI cleanUri,
        String sha256,
        @Nullable Long simHash,
        int qualityScore,
        Set<QualityIssue> issues,
        @Nullable String duplicateOf,
        boolean exactDuplicate,
        Instant cleanedAt) {

    public CleanedVersion {
        issues = Set.copyOf(issues);
    }
}
