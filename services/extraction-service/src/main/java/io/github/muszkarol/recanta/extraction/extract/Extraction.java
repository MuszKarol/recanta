package io.github.muszkarol.recanta.extraction.extract;

import java.net.URI;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Outcome of extracting one document version; kept for idempotency and for operators. */
public record Extraction(
        String tenantId,
        String versionId,
        String documentId,
        String spaceId,
        Status status,
        @Nullable URI textUri,
        @Nullable String language,
        int characters,
        boolean ocr,
        @Nullable Integer pages,
        int tables,
        @Nullable FailureReason failure,
        Instant finishedAt) {

    public enum Status { EXTRACTED, FAILED }
}
