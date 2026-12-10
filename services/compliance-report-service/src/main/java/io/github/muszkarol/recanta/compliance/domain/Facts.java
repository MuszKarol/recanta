package io.github.muszkarol.recanta.compliance.domain;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.List;

/**
 * What Recanta knows about a breach, computed from the recall, its reach snapshot and its timeline. The DPO does
 * not edit facts; a refresh computes them again.
 *
 * @param records   retrievals and answers that carried the data: the approximate number of records concerned
 * @param truncated true when the reach was cut at the depth limit, so the counts are a lower bound
 */
public record Facts(
        String recallId,
        RecallType recallType,
        Severity severity,
        String reason,
        String recallStatus,
        Instant openedAt,
        Instant awarenessAt,
        Instant deadline,
        String impactId,
        String impactHash,
        long dataSubjects,
        List<String> dataCategories,
        long records,
        long agents,
        long users,
        long external,
        long answers,
        long citedAnswers,
        boolean truncated,
        String dpoContact,
        List<Measure> measures) {

    public Facts {
        dataCategories = List.copyOf(dataCategories);
        measures = List.copyOf(measures);
    }

    public boolean personalData() {
        return dataSubjects > 0 || !dataCategories.isEmpty();
    }
}
