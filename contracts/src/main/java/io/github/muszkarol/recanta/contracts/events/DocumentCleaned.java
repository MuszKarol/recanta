package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param qualityScore 0 to 100; low scores point at OCR noise, broken encoding or near-empty text
 * @param duplicateOf  version of another document in the tenant with the same or nearly the same text
 */
public record DocumentCleaned(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        String cleanObjectUri,
        @Nullable String language,
        int characters,
        int qualityScore,
        List<String> qualityIssues,
        @Nullable String duplicateOf,
        boolean exactDuplicate,
        Instant cleanedAt) {

    public DocumentCleaned {
        qualityIssues = List.copyOf(qualityIssues);
    }
}
