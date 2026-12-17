package io.github.muszkarol.recanta.cleaning.clean;

import io.github.muszkarol.recanta.commons.testing.Performance;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("extended")
class CleaningPerformanceTest {

    private static final String PAGE = """
            Regulamin zwrotów - strona %d
            Towar można zwrócić w ciągu 30 dni od dostawy. Zwrot obejmuje koszt wysyłki, jeżeli towar jest wa-
            dliwy. Reklamacje rozpatrujemy w ciągu 14 dni roboczych od dnia ich otrzymania.\u200B
            Kontakt: biuro obsługi klienta, pon.-pt. 8:00-16:00.
            Strona %d z 400
            """;

    private static String document(int pages) {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= pages; i++) {
            text.append(PAGE.formatted(i, i));
        }
        return text.toString();
    }

    private static void clean(String text, int pages) {
        String normalized = TextNormalizer.normalize(text, pages).text();
        QualityScorer.score(normalized, false);
        SimHash.of(SimHash.words(normalized));
    }

    @Test
    void cleansAFourHundredPageDocumentQuickly() {
        String text = document(400);
        Performance.assertWithin(Duration.ofSeconds(3), () -> clean(text, 400));
    }

    @Test
    void scalesLinearlyWithPageCount() {
        Performance.assertScalesLinearly(pages -> {
            String text = document(pages);
            return () -> clean(text, pages);
        }, 300, 8);
    }

    @Test
    void scalesLinearlyOnOneHugeLine() {
        Performance.assertScalesLinearly(size -> {
            String text = "słowo-\n".repeat(size) + "a".repeat(size * 20);
            return () -> clean(text, 1);
        }, 20_000, 8);
    }
}
