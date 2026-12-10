package io.github.muszkarol.recanta.lineage.impact;

import java.util.List;
import java.util.Map;

/**
 * Aggregates of an impact report.
 *
 * @param exposureCounts parties per highest exposure level
 * @param truncated      true when derived versions beyond the depth limit were not followed
 */
public record ImpactSummary(
        long agents,
        long users,
        long external,
        long answers,
        long citedAnswers,
        long artifacts,
        long requests,
        long dataSubjects,
        List<String> dataCategories,
        Map<ExposureLevel, Long> exposureCounts,
        int depthReached,
        boolean truncated) {

    public ImpactSummary {
        dataCategories = List.copyOf(dataCategories);
        exposureCounts = Map.copyOf(exposureCounts);
    }
}
