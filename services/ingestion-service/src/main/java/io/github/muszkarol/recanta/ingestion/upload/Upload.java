package io.github.muszkarol.recanta.ingestion.upload;

import java.net.URI;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record Upload(
        String versionId,
        String tenantId,
        String spaceId,
        String documentId,
        int number,
        String title,
        String filename,
        String contentType,
        long sizeBytes,
        String sha256,
        URI rawUri,
        @Nullable URI textUri,
        @Nullable String language,
        UploadStatus status,
        @Nullable String error,
        String uploadedBy,
        Instant uploadedAt) {

    public Upload extracted(URI text, @Nullable String lang) {
        return new Upload(versionId, tenantId, spaceId, documentId, number, title, filename, contentType, sizeBytes,
                sha256, rawUri, text, lang, UploadStatus.EXTRACTED, null, uploadedBy, uploadedAt);
    }

    public Upload failed(String reason) {
        return new Upload(versionId, tenantId, spaceId, documentId, number, title, filename, contentType, sizeBytes,
                sha256, rawUri, textUri, language, UploadStatus.FAILED, reason, uploadedBy, uploadedAt);
    }
}
