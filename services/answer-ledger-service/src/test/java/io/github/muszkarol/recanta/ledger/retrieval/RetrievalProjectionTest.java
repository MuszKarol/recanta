package io.github.muszkarol.recanta.ledger.retrieval;

import static io.github.muszkarol.recanta.ledger.retrieval.LedgerFixtures.NOW;
import static io.github.muszkarol.recanta.ledger.retrieval.LedgerFixtures.retrieved;
import static io.github.muszkarol.recanta.ledger.retrieval.LedgerFixtures.usage;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.model.UsageType;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RetrievalProjectionTest {

    private final MemoryRetrievals store = new MemoryRetrievals();
    private final RetrievalProjection projection = new RetrievalProjection(store);

    @Test
    void keepsOneRowPerRetrievedChunkWithTheAgent() {
        projection.onUsage(retrieved("evt_1", "req_1", "chk_1", "chk_2"));
        projection.onUsage(retrieved("evt_1", "req_1", "chk_1", "chk_2"));

        assertThat(store.rows).extracting(Retrieval::chunkId).containsExactly("chk_1", "chk_2");
        assertThat(store.rows).allSatisfy(r -> {
            assertThat(r.agentId()).isEqualTo("support-bot");
            assertThat(r.subjectId()).isEqualTo("anna");
        });
    }

    @Test
    void keepsEmptyRetrievalsAndIgnoresDenialsAndCitations() {
        projection.onUsage(retrieved("evt_1", "req_empty"));
        projection.onUsage(usage(UsageType.DENIED, "evt_2", "req_denied"));
        projection.onUsage(usage(UsageType.CITED, "evt_3", "req_cited", "chk_1"));

        assertThat(store.rows).singleElement().satisfies(r -> {
            assertThat(r.requestId()).isEqualTo("req_empty");
            assertThat(r.chunkId()).isNull();
        });
        assertThat(store.purgeBefore(NOW.plus(Duration.ofSeconds(1)))).isEqualTo(1);
    }
}
