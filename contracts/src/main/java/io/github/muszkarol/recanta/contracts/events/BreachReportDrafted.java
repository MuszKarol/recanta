package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.List;

/** A new version of a GDPR breach report draft; {@code deadline} is 72 hours after awareness (Art. 33(1)). */
public record BreachReportDrafted(
        String tenantId,
        String reportId,
        String recallId,
        int version,
        String impactHash,
        long dataSubjects,
        List<String> dataCategories,
        Instant awarenessAt,
        Instant deadline,
        Instant draftedAt) {

    public BreachReportDrafted {
        dataCategories = List.copyOf(dataCategories);
    }
}
