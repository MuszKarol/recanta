package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.Map;

/**
 * @param findingsByType number of PII findings per entity type, e.g. PESEL, EMAIL
 * @param dataSubjects distinct pseudonymized persons found, used for GDPR reach
 * @param suspiciousInstructions fragments that look like instructions aimed at a model
 */
public record DocumentPiiProcessed(
        String tenantId,
        String documentId,
        String versionId,
        String anonymizedObjectUri,
        Map<String, Integer> findingsByType,
        int dataSubjects,
        int suspiciousInstructions,
        Instant processedAt) {

    public DocumentPiiProcessed {
        findingsByType = Map.copyOf(findingsByType);
    }
}
