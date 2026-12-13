package io.github.muszkarol.recanta.cleaning.clean;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QualityScorerTest {

    private static final String GOOD = """
            Klient może zwrócić towar zakupiony w sklepie internetowym w ciągu trzydziestu dni od daty doręczenia
            bez podawania przyczyny. Zwrot pieniędzy następuje w ciągu czternastu dni roboczych od otrzymania
            zwracanego towaru na rachunek bankowy wskazany przez klienta w formularzu zwrotu.""";

    @Test
    void cleanProseScoresFull() {
        var quality = QualityScorer.score(GOOD, false);

        assertThat(quality.score()).isEqualTo(100);
        assertThat(quality.issues()).isEmpty();
    }

    @Test
    void flagsShortText() {
        assertThat(QualityScorer.score("Zwroty: 30 dni.", false).issues()).containsExactly(QualityIssue.TOO_SHORT);
    }

    @Test
    void flagsMojibake() {
        String broken = GOOD.replace("ż", "Å¼").replace("ę", "Ä™").replace("ą", "Ä…").replace("ó", "Ã³");

        assertThat(QualityScorer.score(broken, false).issues()).contains(QualityIssue.ENCODING_ERRORS);
    }

    @Test
    void flagsOcrNoise() {
        String noisy = "Kl!ent mo#e zw|óc!ć tow@r w c!ągu tr$ydz!estu d|n! od d@ty d0ręcz€nia bez pod@wania prz!czyny. "
                .repeat(4);

        var quality = QualityScorer.score(noisy, true);

        assertThat(quality.issues()).contains(QualityIssue.NOISY_TEXT, QualityIssue.OCR);
        assertThat(quality.score()).isLessThanOrEqualTo(70);
    }

    @Test
    void flagsTablesOfNumbersAndRepetition() {
        String numbers = "2024\t12,5\t13,1\t14,0\n".repeat(30);

        assertThat(QualityScorer.score(numbers, false).issues())
                .contains(QualityIssue.LOW_LETTER_RATIO, QualityIssue.REPETITIVE);
    }
}
