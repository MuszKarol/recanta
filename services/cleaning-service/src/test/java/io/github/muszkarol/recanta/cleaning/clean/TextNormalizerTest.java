package io.github.muszkarol.recanta.cleaning.clean;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    @Test
    void removesInvisibleCharactersAndUnifiesForms() {
        String decomposed = "Zaz\u0307o\u0301\u0142c\u0301";
        String text = "\uFEFF" + decomposed + " g\u0119\u015Bl\u0105 ja\u017A\u0144\u200B\u00AD \uFB01rma\u0007 \u00A0 koniec";

        var result = TextNormalizer.normalize(text, null);

        assertThat(result.text()).isEqualTo("Zażółć gęślą jaźń firma koniec");
    }

    @Test
    void joinsWordsSplitAtLineEnd() {
        assertThat(TextNormalizer.normalize("Reklama-\ncje rozpatrujemy\nw ciągu 14 dni. Polsko-\nNiemiecka izba", null).text())
                .isEqualTo("Reklamacje rozpatrujemy\nw ciągu 14 dni. Polsko-\nNiemiecka izba");
    }

    @Test
    void removesRunningHeadersAndFootersOfLongDocuments() {
        StringBuilder text = new StringBuilder();
        for (int page = 1; page <= 4; page++) {
            text.append("ACME sp. z o.o. - Regulamin\n")
                    .append("Treść strony numer ").append(page).append(" z unikalnymi zdaniami ").append("x".repeat(page))
                    .append("\nStrona ").append(page).append(" z 4\n");
        }

        var result = TextNormalizer.normalize(text.toString(), 4);

        assertThat(result.boilerplateLines()).isEqualTo(8);
        assertThat(result.text()).doesNotContain("Strona").doesNotContain("ACME").contains("Treść strony numer 3");
    }

    @Test
    void keepsRepeatedLinesOfShortDocumentsAndTableRows() {
        String rows = "Termin\t30 dni\n".repeat(4);

        assertThat(TextNormalizer.normalize("Uwaga\nUwaga\nUwaga\n", 2).text()).isEqualTo("Uwaga\nUwaga\nUwaga");
        assertThat(TextNormalizer.normalize(rows, 4).boilerplateLines()).isZero();
    }

    @Test
    void collapsesWhitespaceButKeepsCells() {
        assertThat(TextNormalizer.normalize("  a \t b\r\n\r\n\r\n\n c \t\t\n", null).text()).isEqualTo("a\tb\n\nc");
    }
}
