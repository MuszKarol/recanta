package io.github.muszkarol.recanta.retrieval.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextRulesTest {

    @Test
    void fusesRankingsByReciprocalRank() {
        var fused = RankFusion.reciprocal(List.of(List.of("a", "b", "c"), List.of("c", "a")), 60);

        assertThat(fused.keySet()).containsExactly("a", "c", "b");
        assertThat(fused.get("a")).isEqualTo(1.0 / 61 + 1.0 / 62);
    }

    @Test
    void masksPseudonymsOnlyWhenTheGrantAsksForIt() {
        String text = "Klient [PESEL:tok_0123456789abcdef0123] napisał z [EMAIL:tok_aaaaaaaaaaaaaaaaaaaa].";

        assertThat(Redactor.apply(text, Anonymization.MASKED)).isEqualTo("Klient [PESEL] napisał z [EMAIL].");
        assertThat(Redactor.apply(text, Anonymization.PSEUDONYMIZED)).isEqualTo(text);
    }

    @Test
    void stitchesOverlappingChunks() {
        List<String> chunks = List.of(
                "Zwrot towaru jest możliwy w ciągu trzydziestu dni od dostawy.",
                "trzydziestu dni od dostawy. Koszt odesłania pokrywa klient.",
                "Reklamacje rozpatrujemy w czternaście dni.");

        assertThat(ChunkStitcher.stitch(chunks)).isEqualTo("Zwrot towaru jest możliwy w ciągu trzydziestu dni od "
                + "dostawy. Koszt odesłania pokrywa klient.\n\nReklamacje rozpatrujemy w czternaście dni.");
    }

    @Test
    void hashesNormalizedQueriesPerTenant() {
        assertThat(QueryHash.of("acme", "  Zwrot   towaru ")).isEqualTo(QueryHash.of("acme", "zwrot towaru"))
                .hasSize(64).isNotEqualTo(QueryHash.of("other", "zwrot towaru"));
    }
}
