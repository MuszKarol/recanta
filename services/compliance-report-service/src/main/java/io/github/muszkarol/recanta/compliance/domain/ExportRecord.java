package io.github.muszkarol.recanta.compliance.domain;

import java.time.Instant;

/** A rendered report or evidence package in the WORM archive. */
public record ExportRecord(
        String exportId,
        String tenantId,
        String reportId,
        int version,
        ExportFormat format,
        String uri,
        String sha256,
        long sizeBytes,
        String createdBy,
        Instant createdAt) {

    public String fileName() {
        return reportId + "-v" + version + (format == ExportFormat.EVIDENCE ? "-evidence" : "") + "."
                + format.extension();
    }
}
