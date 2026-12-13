package io.github.muszkarol.recanta.contracts.events;

import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @param ocr      whether any of the text came from OCR
 * @param pages    page count when the format has pages
 * @param tables   tables found; their rows are in the text, one per line with tab-separated cells
 * @param metadata document properties such as title, author and creation date
 */
public record DocumentExtracted(
        String tenantId,
        String spaceId,
        String documentId,
        String versionId,
        String textObjectUri,
        @Nullable String language,
        int characters,
        Instant extractedAt,
        boolean ocr,
        @Nullable Integer pages,
        int tables,
        Map<String, String> metadata) {

    public DocumentExtracted {
        metadata = Map.copyOf(metadata);
    }
}
