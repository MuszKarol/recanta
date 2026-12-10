package io.github.muszkarol.recanta.lineage.impact;

import java.time.Instant;
import java.util.List;

/** Immutable snapshot of a dry run; {@code hash} covers every other field and is kept as evidence. */
public record ImpactReport(
        String impactId,
        String tenantId,
        ImpactScope scope,
        List<Target> targets,
        ImpactSummary summary,
        List<Exposure> exposures,
        Instant computedAt,
        String computedBy,
        String hash) {

    public ImpactReport {
        targets = List.copyOf(targets);
        exposures = List.copyOf(exposures);
    }
}
