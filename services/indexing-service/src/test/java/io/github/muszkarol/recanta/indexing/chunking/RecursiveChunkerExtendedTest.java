package io.github.muszkarol.recanta.indexing.chunking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
class RecursiveChunkerExtendedTest {

    private final Random random = new Random(7);

    @ParameterizedTest
    @ValueSource(ints = {100, 256, 800, 1500})
    void keepsEveryChunkWithinItsSize(int size) {
        RecursiveChunker chunker = RecursiveChunker.forStrategy("recursive-" + size);
        for (int round = 0; round < 150; round++) {
            for (Chunk chunk : chunker.split(document())) {
                assertThat(chunk.text().length()).as("round %d", round).isLessThanOrEqualTo(size);
                assertThat(chunk.text()).isNotBlank().isEqualTo(chunk.text().strip());
                assertThat(chunk.tokenCount()).isPositive();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {100, 800})
    void losesNoWordAndKeepsTheirOrder(int size) {
        RecursiveChunker chunker = new RecursiveChunker(size, 0);
        for (int round = 0; round < 150; round++) {
            String text = document();
            String joined = chunker.split(text).stream().map(Chunk::text).collect(Collectors.joining(" "));

            assertThat(words(joined)).as("round %d", round).isEqualTo(words(text));
        }
    }

    @Test
    void numbersChunksFromZero() {
        List<Chunk> chunks = RecursiveChunker.forStrategy("recursive-100").split(document());

        assertThat(chunks).extracting(Chunk::position).containsExactlyElementsOf(IntStream.range(0, chunks.size())
                .boxed().toList());
    }

    @ParameterizedTest
    @ValueSource(ints = {101, 801, 5_000, 300_000})
    void splitsWordsLongerThanAChunk(int length) {
        RecursiveChunker chunker = RecursiveChunker.forStrategy("recursive-100");
        String word = "x".repeat(length);

        List<Chunk> chunks = chunker.split("Początek. " + word + " koniec.");

        assertThat(chunks).allSatisfy(c -> assertThat(c.text().length()).isLessThanOrEqualTo(100));
        assertThat(chunks.stream().map(Chunk::text).collect(Collectors.joining()).replaceAll("[^x]", ""))
                .hasSizeGreaterThanOrEqualTo(length);
    }

    @Test
    void neverCutsASurrogatePair() {
        String word = "\uD83D\uDE00".repeat(500);

        for (Chunk chunk : RecursiveChunker.forStrategy("recursive-101").split(word)) {
            assertThat(chunk.text().codePoints()).allMatch(c -> c == 0x1F600);
        }
    }

    @Test
    void handlesEmptyAndBlankText() {
        RecursiveChunker chunker = RecursiveChunker.forStrategy("recursive-800");

        assertThat(chunker.split("")).isEmpty();
        assertThat(chunker.split(" \n\n\t ")).isEmpty();
    }

    @Test
    void staysFastOnHostileText() {
        List<String> hostile = List.of("a".repeat(300_000), ". ".repeat(150_000), "\n \n".repeat(100_000),
                "\n" + " ".repeat(300_000), "word ".repeat(60_000), "!".repeat(300_000));
        RecursiveChunker chunker = RecursiveChunker.forStrategy("recursive-800");

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> hostile.forEach(chunker::split));
    }

    private String document() {
        List<String> paragraphs = new ArrayList<>();
        for (int p = 0; p < 1 + random.nextInt(6); p++) {
            List<String> sentences = new ArrayList<>();
            for (int s = 0; s < 1 + random.nextInt(12); s++) {
                String sentence = IntStream.range(0, 2 + random.nextInt(25))
                        .mapToObj(w -> "w" + random.nextInt(1000) + "ą".repeat(random.nextInt(3)))
                        .collect(Collectors.joining(" "));
                sentences.add(sentence + ".!?".charAt(random.nextInt(3)));
            }
            paragraphs.add(String.join(" ", sentences));
        }
        return String.join("\n\n", paragraphs);
    }

    private static List<String> words(String text) {
        return Arrays.stream(text.strip().split("\\s+")).filter(w -> !w.isEmpty()).toList();
    }
}
