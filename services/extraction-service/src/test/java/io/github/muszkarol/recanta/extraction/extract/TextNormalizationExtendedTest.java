package io.github.muszkarol.recanta.extraction.extract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class TextNormalizationExtendedTest {

    @ParameterizedTest
    @ValueSource(strings = {"space", "tab", "tabNoNewline", "newline", "formfeed", "mixed", "nbsp", "crlf"})
    void normalizesHostileWhitespaceQuickly(String kind) {
        int n = 300_000;
        String text = switch (kind) {
            case "space" -> " ".repeat(n) + "x";
            case "tab" -> "\t".repeat(n) + "\nx";
            case "tabNoNewline" -> "\t".repeat(n) + "x";
            case "newline" -> "\n".repeat(n) + "x";
            case "formfeed" -> "\f".repeat(n) + "x";
            case "mixed" -> " \t".repeat(n / 2) + "x";
            case "nbsp" -> "\u00A0".repeat(n) + "x";
            default -> "\r\n".repeat(n / 2) + "x";
        };

        String normalized = assertTimeoutPreemptively(Duration.ofSeconds(3), () -> TextExtractor.normalize(text));

        assertThat(normalized).endsWith("x").doesNotContain("\n\n\n").doesNotContain("  ");
    }
}
