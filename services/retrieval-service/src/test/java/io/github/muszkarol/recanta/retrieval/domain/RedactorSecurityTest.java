package io.github.muszkarol.recanta.retrieval.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class RedactorSecurityTest {

    private static final String TOKEN = "tok_0123456789abcdef0123";

    @ParameterizedTest
    @ValueSource(strings = {"PESEL", "NIP", "REGON", "IBAN", "ID_CARD", "EMAIL", "PHONE", "PERSON", "LOCATION"})
    void masksTheTokenOfEveryEntityType(String type) {
        String text = "Klient [" + type + ":" + TOKEN + "] zgłosił sprawę.";

        assertThat(Redactor.apply(text, Anonymization.MASKED)).isEqualTo("Klient [" + type + "] zgłosił sprawę.")
                .doesNotContain("tok_");
    }

    @Test
    void masksEveryMarkerInLongTexts() {
        Random random = new Random(3);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 5_000; i++) {
            text.append("Zdanie ").append(i).append(" [PERSON:tok_")
                    .append(String.format("%020x", random.nextLong() & Long.MAX_VALUE).substring(0, 20)).append("] ");
        }

        assertThat(Redactor.apply(text.toString(), Anonymization.MASKED)).doesNotContain("tok_");
    }

    @ParameterizedTest
    @EnumSource(value = Anonymization.class, names = "MASKED", mode = EnumSource.Mode.EXCLUDE)
    void leavesPseudonymsForOtherLevels(Anonymization level) {
        String text = "[PESEL:" + TOKEN + "]";

        assertThat(Redactor.apply(text, level)).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[PESEL:" + TOKEN + "][EMAIL:" + TOKEN + "]", "[[PESEL:" + TOKEN + "]]",
            "x[PESEL:" + TOKEN + "]y", "[PESEL:" + TOKEN + "]\n[PHONE:" + TOKEN + "]"})
    void masksAdjacentAndNestedMarkers(String text) {
        assertThat(Redactor.apply(text, Anonymization.MASKED)).doesNotContain("tok_");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[pesel:" + TOKEN + "]", "[PESEL: " + TOKEN + "]", "[PESEL:tok_XYZ]", "[PESEL:tok_12]",
            "[PESEL1:" + TOKEN + "]", "[:" + TOKEN + "]"})
    void leavesTextThatIsNotAMarkerAlone(String text) {
        assertThat(Redactor.apply(text, Anonymization.MASKED)).isEqualTo(text);
    }
}
