package io.github.muszkarol.recanta.steward.diff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SentenceDiffTest {

    private static final String OLD = """
            Klient może zwrócić towar w ciągu 30 dni. Zwrot pieniędzy następuje w ciągu 14 dni.
            Koszt odesłania ponosi klient. Reklamacje przyjmuje dział obsługi.""";

    @Test
    void sameTextHasNoChanges() {
        assertThat(SentenceDiff.diff(OLD, OLD.replace("  ", " ").toUpperCase())).isEmpty();
    }

    @Test
    void pairsARewrittenSentenceAndKeepsTheRestAligned() {
        String changed = OLD.replace("w ciągu 14 dni", "w ciągu 7 dni")
                .replace("Reklamacje przyjmuje dział obsługi.", "Reklamacje przyjmuje dział obsługi. Formularz jest online.");

        assertThat(SentenceDiff.diff(OLD, changed)).containsExactly(
                Change.modified("Zwrot pieniędzy następuje w ciągu 14 dni.", "Zwrot pieniędzy następuje w ciągu 7 dni."),
                Change.added("Formularz jest online."));
    }

    @Test
    void reportsRemovedSentence() {
        assertThat(SentenceDiff.diff(OLD, OLD.replace("Koszt odesłania ponosi klient. ", "")))
                .containsExactly(Change.removed("Koszt odesłania ponosi klient."));
    }

    @Test
    void unrelatedReplacementIsRemovalAndAddition() {
        assertThat(SentenceDiff.diff("Biuro jest czynne w poniedziałki.", "Parking znajduje się za budynkiem."))
                .containsExactly(Change.removed("Biuro jest czynne w poniedziałki."),
                        Change.added("Parking znajduje się za budynkiem."));
    }
}
