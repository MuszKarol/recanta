package io.github.muszkarol.recanta.cleaning.clean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.function.Supplier;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("extended")
@Tag("security")
class HostileTextTest {

    static java.util.stream.Stream<String> texts() {
        return java.util.stream.Stream.of(
                "a".repeat(300_000),
                "a".repeat(150_000) + "#" + "b".repeat(150_000),
                "!".repeat(300_000) + "a",
                "a" + "!".repeat(300_000),
                "a" + "!".repeat(300_000) + "b",
                ".-'".repeat(100_000) + "a",
                " ".repeat(300_000) + "x",
                " ".repeat(300_000) + "\t",
                "\t".repeat(300_000) + "\n",
                "\t".repeat(300_000) + "x",
                " \t".repeat(150_000) + "x",
                "\n".repeat(300_000),
                "a-\n".repeat(100_000),
                "\u200B".repeat(300_000),
                "\uFFFD".repeat(300_000),
                "Ã".repeat(300_000),
                ("header line\n" + "x".repeat(50) + "\n").repeat(10_000),
                "word ".repeat(60_000));
    }

    @ParameterizedTest
    @MethodSource("texts")
    void normalizesHostileTextQuickly(String text) {
        TextNormalizer.Normalized result = within(() -> TextNormalizer.normalize(text, 400));

        assertThat(result.text().length()).isLessThanOrEqualTo(text.length());
    }

    @ParameterizedTest
    @MethodSource("texts")
    void scoresHostileTextQuickly(String text) {
        QualityScorer.Quality quality = within(() -> QualityScorer.score(text, false));

        assertThat(quality.score()).isBetween(0, 100);
    }

    private static <T> T within(Supplier<T> work) {
        return assertTimeoutPreemptively(Duration.ofSeconds(3), work::get);
    }
}
