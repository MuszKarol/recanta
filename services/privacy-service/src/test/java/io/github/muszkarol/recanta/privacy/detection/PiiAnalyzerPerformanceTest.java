package io.github.muszkarol.recanta.privacy.detection;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.testing.Performance;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("extended")
class PiiAnalyzerPerformanceTest {

    private static final String PARAGRAPH = """
            Klient Jan Kowalski (PESEL 44051401359, NIP 526-000-12-46) zgłosił reklamację. Kontakt: \
            jan.kowalski@example.com, tel. +48 600 700 800. Zwrot na rachunek PL61 1090 1014 0000 0712 1981 2874. \
            Numer zamówienia 2026-12-0042, faktura 12345678, kwota 1 299,00 zł, dostawa 3-5 dni roboczych.
            """;

    private final PiiAnalyzer analyzer = new PiiAnalyzer(PatternRecognizer.polishDefaults());

    private static String document(int paragraphs) {
        return PARAGRAPH.repeat(paragraphs);
    }

    @Test
    void analyzesAMegabyteOfCustomerMailQuickly() {
        String text = document(3_500);
        assertThat(text.length()).isGreaterThan(900_000);
        assertThat(analyzer.analyze(text, "pl")).hasSizeGreaterThanOrEqualTo(3_500 * 4);

        Performance.assertWithin(Duration.ofSeconds(5), () -> analyzer.analyze(text, "pl"));
    }

    @Test
    void scalesLinearlyWithDocumentSize() {
        Performance.assertScalesLinearly(size -> {
            String text = document(size);
            return () -> analyzer.analyze(text, "pl");
        }, 500, 8);
    }

    @Test
    void scalesLinearlyOnLongDigitRuns() {
        Performance.assertScalesLinearly(size -> {
            String text = "1 2-3 ".repeat(size * 100) + "9".repeat(size * 100);
            return () -> analyzer.analyze(text, "pl");
        }, 200, 8);
    }
}
