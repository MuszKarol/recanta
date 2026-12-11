package io.github.muszkarol.recanta.steward.classify;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.steward.diff.Change;
import java.util.List;
import org.junit.jupiter.api.Test;

class MaterialityRulesTest {

    private static MaterialityRules.Result apply(Change... changes) {
        return MaterialityRules.apply(List.of(changes));
    }

    @Test
    void changedNumberIsMaterial() {
        var result = apply(Change.modified("Zwrot w ciągu 14 dni.", "Zwrot w ciągu 7 dni."));

        assertThat(result.material()).isTrue();
        assertThat(result.reasons()).containsExactly(Reason.NUMBERS);
    }

    @Test
    void addedNegationIsMaterial() {
        var result = apply(Change.modified("Klient może zwrócić towar.", "Klient nie może zwrócić towaru."));

        assertThat(result.reasons()).contains(Reason.OBLIGATION);
    }

    @Test
    void changedMonthIsMaterial() {
        assertThat(apply(Change.modified("Obowiązuje od 1 marca.", "Obowiązuje od 1 kwietnia.")).reasons())
                .containsExactly(Reason.DATES);
    }

    @Test
    void punctuationAndCaseAreCosmetic() {
        var result = apply(Change.modified("Koszt odesłania ponosi klient.", "Koszt odesłania ponosi Klient!"));

        assertThat(result.material()).isFalse();
        assertThat(result.reasons()).containsExactly(Reason.COSMETIC);
        assertThat(result.undecided()).isEmpty();
    }

    @Test
    void rewordingIsLeftToTheModel() {
        Change reworded = Change.modified("Koszt odesłania ponosi klient.", "Za odesłanie płaci kupujący.");

        var result = apply(reworded);

        assertThat(result.material()).isFalse();
        assertThat(result.undecided()).containsExactly(reworded);
    }

    @Test
    void removedSentenceWithAThresholdIsMaterial() {
        assertThat(apply(Change.removed("Zamówienia powyżej 200 zł wysyłamy bezpłatnie.")).material()).isTrue();
    }
}
