package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;

/**
 * An uploaded document carries the receipt of an earlier answer: the answer became new knowledge. Lineage uses
 * the edge to follow a recall transitively.
 */
public record AnswerReingested(
        String tenantId,
        String answerId,
        String spaceId,
        String documentId,
        String versionId,
        Instant detectedAt) {}
