package io.github.muszkarol.recanta.catalog.domain;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** What the steward agent found and suggested for a version; advice for the reviewer, never applied on its own. */
public record VersionScreening(
        String tenantId,
        String versionId,
        boolean screened,
        @Nullable String note,
        Map<String, Integer> residualPii,
        @Nullable String summary,
        List<String> keywords,
        @Nullable String language,
        @Nullable Classification suggestedClassification,
        Instant screenedAt) {

    public VersionScreening {
        residualPii = residualPii == null ? Map.of() : Map.copyOf(residualPii);
        keywords = keywords == null ? List.of() : List.copyOf(keywords);
    }

    public int residualTotal() {
        return residualPii.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** A person must look when the agent could not finish, still saw personal data, or rates the text higher. */
    public boolean needsHumanReview(Classification declared) {
        return !screened || residualTotal() > 0
                || (suggestedClassification != null && suggestedClassification.level() > declared.level());
    }
}
