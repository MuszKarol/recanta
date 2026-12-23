package io.github.muszkarol.recanta.compliance.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** An immutable version of a report; {@code hash} is the SHA-256 of its facts and assessment. */
public record ReportVersion(
        String reportId,
        int version,
        Facts facts,
        @Nullable Assessment assessment,
        String hash,
        String createdBy,
        Instant createdAt) {}
