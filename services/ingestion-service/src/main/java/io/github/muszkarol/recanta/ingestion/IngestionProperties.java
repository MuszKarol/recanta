package io.github.muszkarol.recanta.ingestion;

import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param allowedTypes media types detected from content (not from the client header) that may be ingested;
 *                     images are read by OCR in extraction-service
 */
@ConfigurationProperties("recanta.ingestion")
public record IngestionProperties(
        @Nullable String rawBucket,
        @Nullable Set<String> allowedTypes) {

    public IngestionProperties {
        rawBucket = rawBucket == null ? "recanta-raw" : rawBucket;
        allowedTypes = allowedTypes == null ? Set.of(
                "application/pdf",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.oasis.opendocument.text",
                "application/msword",
                "text/plain",
                "text/markdown",
                "text/html",
                "text/csv",
                "image/png",
                "image/jpeg",
                "image/tiff") : Set.copyOf(allowedTypes);
    }
}
