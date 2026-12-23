package io.github.muszkarol.recanta.indexing.chunking;

import io.github.muszkarol.recanta.commons.testing.Performance;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("extended")
class RecursiveChunkerPerformanceTest {

    private static final String SECTION = """
            ## Zwroty

            Towar można zwrócić w ciągu 30 dni. Zwrot obejmuje koszt wysyłki, jeżeli towar jest wadliwy.
            Reklamacje rozpatrujemy w ciągu 14 dni roboczych. W razie pytań prosimy o kontakt z biurem obsługi.

            """;

    private final RecursiveChunker chunker = RecursiveChunker.forStrategy("recursive-800");

    @Test
    void chunksTwoMegabytesQuickly() {
        String text = SECTION.repeat(8_000);
        Performance.assertWithin(Duration.ofSeconds(3), () -> chunker.split(text));
    }

    @Test
    void scalesLinearlyWithDocumentSize() {
        Performance.assertScalesLinearly(size -> {
            String text = SECTION.repeat(size);
            return () -> chunker.split(text);
        }, 8_000, 8);
    }

    @Test
    void scalesLinearlyWithoutAnyBreakToSplitOn() {
        Performance.assertScalesLinearly(size -> {
            String text = "x".repeat(size);
            return () -> chunker.split(text);
        }, 250_000, 8);
    }
}
