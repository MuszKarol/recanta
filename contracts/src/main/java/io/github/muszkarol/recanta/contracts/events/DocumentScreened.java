package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.PiiSpan;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The steward agent's second look at an anonymized version, before catalog-service decides on review.
 *
 * @param screened               false when the model could not screen the whole text; the version then needs a human
 * @param suspiciousInstructions carried over from privacy-service
 * @param residualPii            personal data the first pass left, counted by type
 * @param residualSpans          where that data sits in the anonymized text
 * @param suggestedClassification level the model would give the text, 0 to 3
 */
public record DocumentScreened(
        String tenantId,
        String documentId,
        String versionId,
        String anonymizedObjectUri,
        int suspiciousInstructions,
        boolean screened,
        @Nullable String note,
        Map<String, Integer> residualPii,
        List<PiiSpan> residualSpans,
        @Nullable String summary,
        List<String> keywords,
        @Nullable String language,
        @Nullable Integer suggestedClassification,
        Instant screenedAt) {

    public DocumentScreened {
        residualPii = residualPii == null ? Map.of() : Map.copyOf(residualPii);
        residualSpans = residualSpans == null ? List.of() : List.copyOf(residualSpans);
        keywords = keywords == null ? List.of() : List.copyOf(keywords);
    }
}
