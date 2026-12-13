package io.github.muszkarol.recanta.extraction;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxTextCharacters extraction stops after this many characters
 * @param ocr               Tesseract settings; OCR is skipped when the binary is not installed
 */
@ConfigurationProperties("recanta.extraction")
public record ExtractionProperties(@Nullable String textBucket, int maxTextCharacters, @Nullable Ocr ocr) {

    /**
     * @param languages Tesseract language packs joined with '+'
     * @param maxPages  pages of one PDF rendered for OCR
     */
    public record Ocr(boolean enabled, @Nullable String languages, @Nullable String tesseractPath,
            @Nullable Duration timeout, int maxPages) {

        public Ocr {
            languages = languages == null ? "pol+eng" : languages;
            timeout = timeout == null ? Duration.ofMinutes(5) : timeout;
            maxPages = maxPages <= 0 ? 200 : maxPages;
        }
    }

    public ExtractionProperties {
        textBucket = textBucket == null ? "recanta-text" : textBucket;
        maxTextCharacters = maxTextCharacters <= 0 ? 5_000_000 : maxTextCharacters;
        ocr = ocr == null ? new Ocr(true, null, null, null, 0) : ocr;
    }
}
