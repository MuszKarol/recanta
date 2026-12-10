package io.github.muszkarol.recanta.indexing.chunking;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RecursiveChunkerTest {

    @Test
    void shortTextIsOneChunk() {
        List<Chunk> chunks = new RecursiveChunker(200, 20).split("Zwrot w ciągu 30 dni.");

        assertThat(chunks).singleElement().satisfies(c -> {
            assertThat(c.position()).isZero();
            assertThat(c.text()).isEqualTo("Zwrot w ciągu 30 dni.");
        });
    }

    @Test
    void respectsMaximumSizeAndOverlapsNeighbours() {
        String sentence = "Klient [PESEL:tok_0123456789abcdef0123] może zwrócić towar w ciągu trzydziestu dni. ";
        List<Chunk> chunks = new RecursiveChunker(200, 40).split(sentence.repeat(20));

        assertThat(chunks).hasSizeGreaterThan(5).allSatisfy(c -> assertThat(c.text().length()).isLessThanOrEqualTo(200));
        assertThat(chunks).extracting(Chunk::position).containsExactlyElementsOf(
                java.util.stream.IntStream.range(0, chunks.size()).boxed().toList());
        for (Chunk c : chunks) {
            assertThat(c.text()).doesNotContainPattern("\\[PESEL:tok_[0-9a-f]*$").doesNotStartWith("tok_");
        }
        String endOfFirst = chunks.get(0).text().substring(chunks.get(0).text().length() - 10);
        assertThat(chunks.get(1).text()).contains(endOfFirst);
    }

    @Test
    void keepsParagraphsTogetherWhenTheyFit() {
        List<Chunk> chunks = new RecursiveChunker(100, 0).split("A".repeat(60) + "\n\n" + "B".repeat(60));

        assertThat(chunks).extracting(Chunk::text).containsExactly("A".repeat(60), "B".repeat(60));
    }

    @Test
    void parsesStrategyName() {
        assertThat(RecursiveChunker.forStrategy("recursive-800").split("x")).hasSize(1);
    }
}
