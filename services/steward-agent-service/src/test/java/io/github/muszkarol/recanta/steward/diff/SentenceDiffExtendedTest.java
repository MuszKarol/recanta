package io.github.muszkarol.recanta.steward.diff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import io.github.muszkarol.recanta.steward.classify.MaterialityRules;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
class SentenceDiffExtendedTest {

    private static final String[] WORDS = {"urlop", "pracownik", "dni", "wniosek", "przełożony", "termin", "umowa",
            "wynagrodzenie", "zespół", "dział", "kadry", "okres", "roczny", "płatny", "zgoda", "zasady"};

    private final Random random = new Random(42);

    @Test
    void reportsNothingForTheSameText() {
        for (int round = 0; round < 200; round++) {
            String text = document(5 + random.nextInt(60));
            assertThat(SentenceDiff.diff(text, text)).isEmpty();
            assertThat(SentenceDiff.diff(text, text.toUpperCase(java.util.Locale.ROOT).toLowerCase(java.util.Locale.ROOT)
                    .replace(" ", "  "))).isEmpty();
        }
    }

    @Test
    void findsEachSingleEdit() {
        for (int round = 0; round < 300; round++) {
            List<String> sentences = sentences(10 + random.nextInt(40));
            List<String> edited = new ArrayList<>(sentences);
            int at = random.nextInt(sentences.size());
            String replacement = "Zmieniono zasadę numer " + round + " dotyczącą okresu wypowiedzenia.";
            switch (random.nextInt(3)) {
                case 0 -> edited.add(at, replacement);
                case 1 -> edited.remove(at);
                default -> edited.set(at, replacement);
            }
            List<Change> changes = SentenceDiff.diff(String.join(" ", sentences), String.join(" ", edited));

            assertThat(changes).as("round %d", round).hasSizeBetween(1, 2);
        }
    }

    @Test
    void neverInventsTextThatWasNotThere() {
        for (int round = 0; round < 200; round++) {
            String before = document(1 + random.nextInt(30));
            String after = document(1 + random.nextInt(30));
            for (Change change : SentenceDiff.diff(before, after)) {
                if (change.before() != null) {
                    assertThat(before).contains(change.before());
                }
                if (change.after() != null) {
                    assertThat(after).contains(change.after());
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {2_000, 20_000})
    void staysFastOnRewrittenDocuments(int count) {
        String before = IntStream.range(0, count).mapToObj(i -> "Zasada " + i + " obowiązuje od dziś.")
                .collect(Collectors.joining(" "));
        String after = IntStream.range(0, count).mapToObj(i -> "Reguła " + (i * 7) + " przestaje obowiązywać jutro.")
                .collect(Collectors.joining(" "));

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            List<Change> changes = SentenceDiff.diff(before, after);
            assertThat(changes).isNotEmpty();
            MaterialityRules.apply(changes);
        });
    }

    @Test
    void staysFastOnHostileText() {
        List<String> hostile = List.of("a".repeat(300_000), ".".repeat(300_000), "\n".repeat(300_000),
                "1,".repeat(150_000) + "%", "1.".repeat(150_000), (" " + "9".repeat(10)).repeat(30_000));

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            for (String text : hostile) {
                MaterialityRules.apply(SentenceDiff.diff(text, text + " Nowe zdanie 5%."));
                MaterialityRules.apply(SentenceDiff.diff("Krótki tekst 10 dni.", text));
            }
        });
    }

    private String document(int count) {
        return String.join(" ", sentences(count));
    }

    private List<String> sentences(int count) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int words = 4 + random.nextInt(10);
            String s = IntStream.range(0, words).mapToObj(w -> WORDS[random.nextInt(WORDS.length)])
                    .collect(Collectors.joining(" "));
            out.add(Character.toUpperCase(s.charAt(0)) + s.substring(1) + " " + i + ".");
        }
        return out;
    }
}
