package io.github.muszkarol.recanta.ingestion;

import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param allowedTypes media types detected from content (not from the client header) that may be ingested
 * @param maxTextCharacters extraction stops after this many characters
 */
@ConfigurationProperties("recanta.ingestion")
public record IngestionProperties(
        @Nullable String rawBucket,
        @Nullable String textBucket,
        @Nullable Set<String> allowedTypes,
        int maxTextCharacters) {

    public IngestionProperties {
        rawBucket = rawBucket == null ? "recanta-raw" : rawBucket;
        textBucket = textBucket == null ? "recanta-text" : textBucket;
        allowedTypes = allowedTypes == null ? Set.of(
                "application/pdf",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.oasis.opendocument.text",
                "application/msword",
                "text/plain",
                "text/markdown",
                "text/html",
                "text/csv") : Set.copyOf(allowedTypes);
        maxTextCharacters = maxTextCharacters <= 0 ? 5_000_000 : maxTextCharacters;
    }
}
